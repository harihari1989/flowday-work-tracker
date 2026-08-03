export type Area = "work" | "personal";
export type Horizon = "day" | "week" | "month" | "year";

export type SyncStep = {
  id: string;
  title: string;
  done: boolean;
  minutes: number;
  updatedAt?: number;
};

export type SyncTask = {
  id: string;
  title: string;
  area: Area;
  horizon: Horizon;
  when: string;
  kind: "focus" | "errand" | "admin" | "routine";
  lane: string;
  steps: SyncStep[];
  updatedAt?: number;
};

export type SyncCapsule = {
  version: 1;
  createdAt: number;
  salt: string;
  iv: string;
  ciphertext: string;
};

const encoder = new TextEncoder();
const decoder = new TextDecoder();

function bytesToBase64(bytes: Uint8Array) {
  let binary = "";
  for (let index = 0; index < bytes.length; index += 0x8000) {
    binary += String.fromCharCode(...bytes.subarray(index, index + 0x8000));
  }
  return btoa(binary);
}

function base64ToBytes(value: string) {
  const binary = atob(value);
  return Uint8Array.from(binary, (character) => character.charCodeAt(0));
}

async function capsuleKey(code: string, salt: Uint8Array, usage: KeyUsage[]) {
  const material = await crypto.subtle.importKey("raw", encoder.encode(code), "PBKDF2", false, ["deriveKey"]);
  return crypto.subtle.deriveKey(
    { name: "PBKDF2", hash: "SHA-256", salt, iterations: 210_000 },
    material,
    { name: "AES-GCM", length: 256 },
    false,
    usage,
  );
}

function randomPairingCode() {
  const random = crypto.getRandomValues(new Uint32Array(1))[0];
  return String(random % 100_000_000).padStart(8, "0");
}

export async function createSyncCapsule(tasks: SyncTask[]) {
  const code = randomPairingCode();
  const salt = crypto.getRandomValues(new Uint8Array(16));
  const iv = crypto.getRandomValues(new Uint8Array(12));
  const key = await capsuleKey(code, salt, ["encrypt"]);
  const plaintext = encoder.encode(JSON.stringify({ version: 1, tasks }));
  const ciphertext = await crypto.subtle.encrypt({ name: "AES-GCM", iv }, key, plaintext);
  const capsule: SyncCapsule = {
    version: 1,
    createdAt: Date.now(),
    salt: bytesToBase64(salt),
    iv: bytesToBase64(iv),
    ciphertext: bytesToBase64(new Uint8Array(ciphertext)),
  };
  return { capsule, code };
}

function isSyncTask(value: unknown): value is SyncTask {
  if (!value || typeof value !== "object") return false;
  const task = value as Partial<SyncTask>;
  return typeof task.id === "string" && typeof task.title === "string" && Array.isArray(task.steps);
}

export async function openSyncCapsule(encoded: string, code: string): Promise<SyncTask[]> {
  const capsule = JSON.parse(encoded) as Partial<SyncCapsule>;
  if (capsule.version !== 1 || !capsule.salt || !capsule.iv || !capsule.ciphertext) {
    throw new Error("This is not a Flowday sync capsule.");
  }
  const normalizedCode = code.replace(/\D/g, "");
  if (normalizedCode.length !== 8) throw new Error("Enter the 8-digit code shown on the other phone.");
  try {
    const salt = base64ToBytes(capsule.salt);
    const iv = base64ToBytes(capsule.iv);
    const key = await capsuleKey(normalizedCode, salt, ["decrypt"]);
    const plaintext = await crypto.subtle.decrypt(
      { name: "AES-GCM", iv },
      key,
      base64ToBytes(capsule.ciphertext),
    );
    const payload = JSON.parse(decoder.decode(plaintext)) as { version?: number; tasks?: unknown[] };
    if (payload.version !== 1 || !Array.isArray(payload.tasks) || !payload.tasks.every(isSyncTask)) {
      throw new Error("The capsule contains an unsupported plan.");
    }
    return payload.tasks;
  } catch (error) {
    if (error instanceof Error && error.message.includes("unsupported plan")) throw error;
    throw new Error("That code does not unlock this capsule, or the file was damaged.");
  }
}

function newest<T extends { updatedAt?: number }>(left: T, right: T): T {
  const leftTime = left.updatedAt ?? 0;
  const rightTime = right.updatedAt ?? 0;
  if (leftTime !== rightTime) return leftTime > rightTime ? left : right;
  return JSON.stringify(left) >= JSON.stringify(right) ? left : right;
}

function mergeSteps(local: SyncStep[], remote: SyncStep[], preferredOrder: SyncStep[]) {
  const byId = new Map<string, SyncStep>();
  for (const step of [...local, ...remote]) {
    const present = byId.get(step.id);
    byId.set(step.id, present ? newest(present, step) : step);
  }
  const positions = new Map(preferredOrder.map((step, index) => [step.id, index]));
  return [...byId.values()].sort((left, right) => {
    const leftPosition = positions.get(left.id) ?? Number.MAX_SAFE_INTEGER;
    const rightPosition = positions.get(right.id) ?? Number.MAX_SAFE_INTEGER;
    return leftPosition - rightPosition || left.id.localeCompare(right.id);
  });
}

/** A deterministic, conflict-safe union. Running it on both phones produces the same plan. */
export function mergeTasks(local: SyncTask[], remote: SyncTask[]): SyncTask[] {
  const byId = new Map<string, SyncTask>();
  for (const task of [...local, ...remote]) {
    const present = byId.get(task.id);
    if (!present) {
      byId.set(task.id, task);
      continue;
    }
    const base = newest(present, task);
    byId.set(task.id, {
      ...base,
      updatedAt: Math.max(present.updatedAt ?? 0, task.updatedAt ?? 0),
      steps: mergeSteps(present.steps, task.steps, base.steps),
    });
  }
  return [...byId.values()].sort((left, right) => {
    const timeDifference = (right.updatedAt ?? 0) - (left.updatedAt ?? 0);
    return timeDifference || left.id.localeCompare(right.id);
  });
}
