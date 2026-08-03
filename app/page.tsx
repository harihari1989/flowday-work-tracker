"use client";

import {
  ArrowRight,
  BarChart3,
  BriefcaseBusiness,
  CalendarDays,
  Check,
  ChevronDown,
  Circle,
  Clock3,
  GitBranch,
  Home,
  Inbox,
  ListTodo,
  Mic,
  Pause,
  Play,
  Plus,
  Route,
  Send,
  Settings,
  ShieldCheck,
  Share2,
  Sparkles,
  Square,
  UserRound,
  Wifi,
  X,
  Zap,
} from "lucide-react";
import { useEffect, useMemo, useRef, useState } from "react";
import {
  createSyncCapsule,
  mergeTasks,
  openSyncCapsule,
  type Area,
  type Horizon,
  type SyncStep as Step,
  type SyncTask as Task,
} from "./local-sync";

type View = "plan" | "pipeline" | "insights";

const STARTER_TASKS: Task[] = [
  {
    id: "launch-brief",
    title: "Finish launch brief",
    area: "work",
    horizon: "day",
    when: "9:00 AM",
    kind: "focus",
    lane: "Deep work",
    steps: [
      { id: "brief-1", title: "Shape the opening story", done: true, minutes: 25 },
      { id: "brief-2", title: "Add launch metrics", done: true, minutes: 20 },
      { id: "brief-3", title: "Tighten recommendations", done: false, minutes: 30 },
      { id: "brief-4", title: "Share with the team", done: false, minutes: 10 },
    ],
  },
  {
    id: "groceries",
    title: "Weekly groceries",
    area: "personal",
    horizon: "day",
    when: "12:30 PM",
    kind: "errand",
    lane: "North loop",
    steps: [
      { id: "grocery-1", title: "Review pantry and make list", done: true, minutes: 10 },
      { id: "grocery-2", title: "Order staples for pickup", done: false, minutes: 10 },
      { id: "grocery-3", title: "Collect order", done: false, minutes: 20 },
    ],
  },
  {
    id: "dry-cleaning",
    title: "Pick up dry cleaning",
    area: "personal",
    horizon: "day",
    when: "1:00 PM",
    kind: "errand",
    lane: "North loop",
    steps: [
      { id: "dry-1", title: "Confirm order is ready", done: false, minutes: 3 },
      { id: "dry-2", title: "Collect on grocery route", done: false, minutes: 10 },
    ],
  },
  {
    id: "design-review",
    title: "Design review with Maya",
    area: "work",
    horizon: "day",
    when: "2:30 PM",
    kind: "admin",
    lane: "Collaboration",
    steps: [
      { id: "review-1", title: "Collect open decisions", done: true, minutes: 10 },
      { id: "review-2", title: "Run review", done: false, minutes: 30 },
      { id: "review-3", title: "Post decisions", done: false, minutes: 10 },
    ],
  },
  {
    id: "planning",
    title: "Map next week’s priorities",
    area: "work",
    horizon: "week",
    when: "Friday",
    kind: "focus",
    lane: "Planning",
    steps: [
      { id: "plan-1", title: "Review commitments", done: false, minutes: 15 },
      { id: "plan-2", title: "Choose three outcomes", done: false, minutes: 15 },
      { id: "plan-3", title: "Reserve focus blocks", done: false, minutes: 10 },
    ],
  },
  {
    id: "home-refresh",
    title: "Refresh the home office",
    area: "personal",
    horizon: "month",
    when: "Aug 18",
    kind: "routine",
    lane: "Home",
    steps: [
      { id: "home-1", title: "Measure and set budget", done: true, minutes: 20 },
      { id: "home-2", title: "Choose lighting", done: false, minutes: 30 },
      { id: "home-3", title: "Declutter desk", done: false, minutes: 45 },
    ],
  },
  {
    id: "craft-goal",
    title: "Build a sustainable creative practice",
    area: "personal",
    horizon: "year",
    when: "2026",
    kind: "focus",
    lane: "Growth",
    steps: [
      { id: "craft-1", title: "Pick a weekly cadence", done: true, minutes: 20 },
      { id: "craft-2", title: "Complete twelve small projects", done: false, minutes: 720 },
      { id: "craft-3", title: "Publish a year-end collection", done: false, minutes: 180 },
    ],
  },
];

const HORIZONS: Array<{ id: Horizon; label: string; helper: string }> = [
  { id: "day", label: "Day", helper: "Today" },
  { id: "week", label: "Week", helper: "Aug 3–9" },
  { id: "month", label: "Month", helper: "August" },
  { id: "year", label: "Year", helper: "2026" },
];

const STORAGE_KEY = "flowday.tasks.v1";

function taskProgress(task: Task) {
  if (!task.steps.length) return 0;
  return Math.round((task.steps.filter((step) => step.done).length / task.steps.length) * 100);
}

function uid(prefix: string) {
  return `${prefix}-${Date.now()}-${Math.random().toString(36).slice(2, 7)}`;
}

function makeSteps(title: string, area: Area): Step[] {
  const lower = title.toLowerCase();
  let pieces: Array<[string, number]>;

  if (/grocer|shop|pick up|drop off|errand|return|pharmacy/.test(lower)) {
    pieces = [
      ["Confirm the list, hours, and what to bring", 8],
      ["Group the stop with nearby errands", 5],
      ["Complete the stop", 20],
      ["Put items away and close the loop", 5],
    ];
  } else if (/call|book|schedule|appointment|email|reply/.test(lower)) {
    pieces = [
      ["Gather the context and desired outcome", 8],
      ["Make contact or send the request", 12],
      ["Confirm the next step on the calendar", 5],
    ];
  } else if (area === "work") {
    pieces = [
      ["Define the finished outcome", 10],
      ["Create the smallest useful first pass", 25],
      ["Review, tighten, and resolve gaps", 20],
      ["Share it and capture the next action", 10],
    ];
  } else {
    pieces = [
      ["Decide what done looks like", 5],
      ["Prepare what you need", 10],
      ["Complete one focused pass", 25],
      ["Reset the space and note any follow-up", 8],
    ];
  }

  const updatedAt = Date.now();
  return pieces.map(([stepTitle, minutes]) => ({ id: uid("step"), title: stepTitle, done: false, minutes, updatedAt }));
}

function makeTask(title: string, area: Area, horizon: Horizon): Task {
  const lower = title.toLowerCase();
  const isErrand = /grocer|shop|pick up|drop off|errand|return|pharmacy/.test(lower);
  const isAdmin = /call|book|schedule|appointment|email|reply/.test(lower);
  return {
    id: uid("task"),
    title: title.trim(),
    area,
    horizon,
    when: horizon === "day" ? "Next open block" : horizon === "week" ? "This week" : horizon === "month" ? "This month" : "This year",
    kind: isErrand ? "errand" : isAdmin ? "admin" : "focus",
    lane: isErrand ? "Errand loop" : isAdmin ? "Quick wins" : area === "work" ? "Deep work" : "Personal focus",
    steps: makeSteps(title, area),
    updatedAt: Date.now(),
  };
}

function formatMinutes(minutes: number) {
  if (minutes < 60) return `${minutes}m`;
  const hours = Math.floor(minutes / 60);
  const rest = minutes % 60;
  return rest ? `${hours}h ${rest}m` : `${hours}h`;
}

function HorizonSwitch({ value, onChange }: { value: Horizon; onChange: (value: Horizon) => void }) {
  return (
    <div className="horizon-switch" aria-label="Planning horizon">
      {HORIZONS.map((item) => (
        <button
          className={value === item.id ? "active" : ""}
          key={item.id}
          onClick={() => onChange(item.id)}
          type="button"
        >
          <span>{item.label}</span>
          <small>{item.helper}</small>
        </button>
      ))}
    </div>
  );
}

export default function HomePage() {
  const [tasks, setTasks] = useState<Task[]>(STARTER_TASKS);
  const [area, setArea] = useState<Area>("work");
  const [horizon, setHorizon] = useState<Horizon>("day");
  const [view, setView] = useState<View>("plan");
  const [draft, setDraft] = useState("");
  const [composerOpen, setComposerOpen] = useState(false);
  const [voiceOpen, setVoiceOpen] = useState(false);
  const [syncOpen, setSyncOpen] = useState(false);
  const [syncCode, setSyncCode] = useState("");
  const [syncImportCode, setSyncImportCode] = useState("");
  const [syncCapsule, setSyncCapsule] = useState<string | null>(null);
  const [syncStatus, setSyncStatus] = useState("Ready for a private phone-to-phone handoff.");
  const [syncBusy, setSyncBusy] = useState(false);
  const [listening, setListening] = useState(false);
  const [voiceMessage, setVoiceMessage] = useState("");
  const [voiceReply, setVoiceReply] = useState("Tell me what needs doing. I’ll turn it into a realistic plan on this device.");
  const [expandedId, setExpandedId] = useState<string | null>("launch-brief");
  const [focusRunning, setFocusRunning] = useState(false);
  const [focusSeconds, setFocusSeconds] = useState(25 * 60);
  const recognitionRef = useRef<{ start: () => void; stop: () => void } | null>(null);
  const syncFileRef = useRef<HTMLInputElement>(null);

  useEffect(() => {
    const hydration = window.setTimeout(() => {
      try {
        const saved = localStorage.getItem(STORAGE_KEY);
        if (saved) setTasks(JSON.parse(saved));
      } catch {
        // Keep the thoughtfully seeded plan if saved data is unavailable.
      }
    }, 0);
    if ("serviceWorker" in navigator) navigator.serviceWorker.register("/sw.js").catch(() => undefined);
    return () => window.clearTimeout(hydration);
  }, []);

  useEffect(() => {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(tasks));
  }, [tasks]);

  useEffect(() => {
    if (!focusRunning) return;
    const timer = window.setInterval(() => {
      setFocusSeconds((seconds) => {
        if (seconds <= 1) {
          setFocusRunning(false);
          return 25 * 60;
        }
        return seconds - 1;
      });
    }, 1000);
    return () => window.clearInterval(timer);
  }, [focusRunning]);

  const visibleTasks = useMemo(
    () => tasks.filter((task) => task.area === area && task.horizon === horizon),
    [tasks, area, horizon],
  );
  const allPeriodTasks = useMemo(() => tasks.filter((task) => task.horizon === horizon), [tasks, horizon]);
  const doneSteps = allPeriodTasks.flatMap((task) => task.steps).filter((step) => step.done).length;
  const allSteps = allPeriodTasks.flatMap((task) => task.steps).length;
  const overallProgress = allSteps ? Math.round((doneSteps / allSteps) * 100) : 0;
  const focusTask = visibleTasks.find((task) => task.steps.some((step) => !step.done)) ?? visibleTasks[0];
  const errandTasks = tasks.filter((task) => task.kind === "errand" && task.horizon === "day" && task.steps.some((step) => !step.done));
  const openMinutes = visibleTasks.reduce(
    (sum, task) => sum + task.steps.filter((step) => !step.done).reduce((taskSum, step) => taskSum + step.minutes, 0),
    0,
  );

  function addTask(value = draft) {
    const clean = value.trim();
    if (!clean) return;
    setTasks((current) => [makeTask(clean, area, horizon), ...current]);
    setDraft("");
    setComposerOpen(false);
  }

  function completeStep(taskId: string, stepId: string) {
    // This timestamp is deliberately captured from a user action for cross-device conflict resolution.
    // eslint-disable-next-line react-hooks/purity
    const updatedAt = Date.now();
    setTasks((current) =>
      current.map((task) =>
        task.id === taskId
          ? { ...task, updatedAt, steps: task.steps.map((step) => (step.id === stepId ? { ...step, done: !step.done, updatedAt } : step)) }
          : task,
      ),
    );
  }

  function downloadCapsule(file: File) {
    const url = URL.createObjectURL(file);
    const anchor = document.createElement("a");
    anchor.href = url;
    anchor.download = file.name;
    anchor.click();
    window.setTimeout(() => URL.revokeObjectURL(url), 1_000);
  }

  async function shareSyncCapsule() {
    setSyncBusy(true);
    setSyncStatus("Encrypting your plan on this phone…");
    try {
      const { capsule, code } = await createSyncCapsule(tasks);
      const file = new File(
        [JSON.stringify(capsule)],
        `flowday-${new Date().toISOString().slice(0, 10)}.flowday`,
        { type: "application/vnd.flowday.sync+json" },
      );
      setSyncCode(code);
      const canShareFile = typeof navigator.share === "function" &&
        (typeof navigator.canShare !== "function" || navigator.canShare({ files: [file] }));
      if (canShareFile) {
        await navigator.share({ title: "Flowday private sync", files: [file] });
        setSyncStatus("Capsule shared. Tell the other phone the code separately, then have it import the file.");
      } else {
        downloadCapsule(file);
        setSyncStatus("Capsule downloaded. Send it with Quick Share or another direct nearby transfer.");
      }
    } catch (error) {
      setSyncStatus(error instanceof DOMException && error.name === "AbortError" ? "Sharing cancelled — your plan stayed on this phone." : "Could not create the capsule. Try again.");
    } finally {
      setSyncBusy(false);
    }
  }

  async function importSyncCapsule() {
    if (!syncCapsule) {
      syncFileRef.current?.click();
      return;
    }
    setSyncBusy(true);
    setSyncStatus("Unlocking and merging on this phone…");
    try {
      const remoteTasks = await openSyncCapsule(syncCapsule, syncImportCode);
      const merged = mergeTasks(tasks, remoteTasks);
      setTasks(merged);
      setSyncCapsule(null);
      setSyncImportCode("");
      setSyncStatus(`Merged ${remoteTasks.length} shared tasks. Newer step changes won; nothing was uploaded.`);
    } catch (error) {
      setSyncStatus(error instanceof Error ? error.message : "Could not open that capsule.");
    } finally {
      setSyncBusy(false);
    }
  }

  function listen() {
    const globalWithSpeech = window as typeof window & {
      SpeechRecognition?: new () => {
        continuous: boolean;
        interimResults: boolean;
        lang: string;
        onresult: (event: { results: ArrayLike<{ 0: { transcript: string } }> }) => void;
        onend: () => void;
        onerror: () => void;
        start: () => void;
        stop: () => void;
      };
      webkitSpeechRecognition?: new () => {
        continuous: boolean;
        interimResults: boolean;
        lang: string;
        onresult: (event: { results: ArrayLike<{ 0: { transcript: string } }> }) => void;
        onend: () => void;
        onerror: () => void;
        start: () => void;
        stop: () => void;
      };
    };
    const Recognition = globalWithSpeech.SpeechRecognition ?? globalWithSpeech.webkitSpeechRecognition;
    if (!Recognition) {
      setVoiceReply("Voice recognition is not available in this browser. You can still type below; Android uses its on-device recognizer when available.");
      return;
    }
    const recognition = new Recognition();
    recognition.continuous = false;
    recognition.interimResults = false;
    recognition.lang = "en-US";
    recognition.onresult = (event) => {
      const transcript = event.results[0]?.[0]?.transcript ?? "";
      setVoiceMessage(transcript);
      setDraft(transcript);
      setVoiceReply(`I heard “${transcript}”. Send it and I’ll break it into a plan.`);
    };
    recognition.onend = () => setListening(false);
    recognition.onerror = () => {
      setListening(false);
      setVoiceReply("I couldn’t hear that clearly. Try once more or type the task.");
    };
    recognitionRef.current = recognition;
    setListening(true);
    recognition.start();
  }

  function sendVoicePlan() {
    const clean = voiceMessage.trim();
    if (!clean) return;
    const phrases = clean.split(/\s+(?:and then|then|and)\s+/i).filter(Boolean);
    setTasks((current) => [...phrases.map((phrase) => makeTask(phrase, area, horizon)), ...current]);
    setVoiceReply(
      phrases.length > 1
        ? `Done — I made ${phrases.length} tasks and arranged each into a small sequence. Errands will appear together in the route pipeline.`
        : "Done — I composed that into a clear sequence and placed it in your open plan.",
    );
    setVoiceMessage("");
  }

  const timerLabel = `${String(Math.floor(focusSeconds / 60)).padStart(2, "0")}:${String(focusSeconds % 60).padStart(2, "0")}`;

  return (
    <main className="app-shell">
      <aside className="sidebar">
        <button className="brand" onClick={() => setView("plan")} aria-label="Flowday home" type="button">
          <span className="brand-mark"><GitBranch size={19} /></span>
          <span>Flowday</span>
        </button>

        <nav className="side-nav" aria-label="Main navigation">
          <p>PLAN</p>
          <button className={view === "plan" ? "selected" : ""} onClick={() => setView("plan")} type="button">
            <Home size={18} /> Today <span className="nav-count">{tasks.filter((task) => task.horizon === "day").length}</span>
          </button>
          <button className={view === "pipeline" ? "selected" : ""} onClick={() => setView("pipeline")} type="button">
            <Route size={18} /> Pipelines
          </button>
          <button className={view === "insights" ? "selected" : ""} onClick={() => setView("insights")} type="button">
            <BarChart3 size={18} /> Insights
          </button>

          <p>SPACES</p>
          <button className={area === "work" ? "space-selected" : ""} onClick={() => { setArea("work"); setView("plan"); }} type="button">
            <span className="space-dot work-dot" /> Work
          </button>
          <button className={area === "personal" ? "space-selected" : ""} onClick={() => { setArea("personal"); setView("plan"); }} type="button">
            <span className="space-dot personal-dot" /> Personal
          </button>
        </nav>

        <div className="sidebar-spacer" />
        <div className="privacy-note"><Zap size={16} /><span>Local-first<br /><small>Your plan stays on this device</small></span></div>
        <button className="profile-row" type="button"><span>HS</span><div><strong>My workspace</strong><small>Personal plan</small></div><Settings size={17} /></button>
      </aside>

      <section className="workspace">
        <header className="topbar">
          <div className="mobile-brand"><span className="brand-mark"><GitBranch size={18} /></span><strong>Flowday</strong></div>
          <div className="today-label"><span className="live-dot" /> Monday, August 3</div>
          <div className="top-actions">
            <button className="sync-button" onClick={() => setSyncOpen(true)} type="button"><Wifi size={17} /> <span>Local sync</span></button>
            <button className="voice-button" onClick={() => setVoiceOpen(true)} type="button"><Mic size={17} /> <span>Talk to Flowday</span></button>
            <button className="icon-button" aria-label="Open inbox" type="button"><Inbox size={19} /><i /></button>
          </div>
        </header>

        <div className="content-wrap">
          {view === "plan" && (
            <>
              <section className="welcome-row">
                <div>
                  <p className="eyebrow">{area === "work" ? "WORKSPACE" : "PERSONAL SPACE"}</p>
                  <h1>Good morning, Hari.</h1>
                  <p>You have <strong>{visibleTasks.filter((task) => taskProgress(task) < 100).length} open tasks</strong> and about <strong>{formatMinutes(openMinutes)}</strong> planned.</p>
                </div>
                <div className="day-progress" aria-label={`${overallProgress}% of plan complete`}>
                  <div className="progress-ring" style={{ "--progress": `${overallProgress * 3.6}deg` } as React.CSSProperties}><span>{overallProgress}%</span></div>
                  <div><strong>Plan progress</strong><small>{doneSteps} of {allSteps} steps complete</small></div>
                </div>
              </section>

              <HorizonSwitch value={horizon} onChange={setHorizon} />

              <section className="quick-add">
                <button className="add-orb" onClick={() => setComposerOpen(true)} aria-label="Add task details" type="button"><Plus size={20} /></button>
                <input
                  value={draft}
                  onChange={(event) => setDraft(event.target.value)}
                  onKeyDown={(event) => { if (event.key === "Enter") addTask(); }}
                  placeholder={`Add a ${area} task — Flowday will break it into steps`}
                  aria-label="New task"
                />
                <button className="quick-mic" onClick={() => { setVoiceOpen(true); window.setTimeout(listen, 100); }} aria-label="Add task with voice" type="button"><Mic size={18} /></button>
                <button className="compose-link" onClick={() => addTask()} disabled={!draft.trim()} type="button">Compose <Sparkles size={16} /></button>
              </section>

              {visibleTasks.length ? (
                <div className="planner-grid">
                  <section className="task-column">
                    <div className="section-heading"><div><span className={`space-dot ${area === "work" ? "work-dot" : "personal-dot"}`} /><h2>{area === "work" ? "Work" : "Personal"} plan</h2></div><small>{visibleTasks.length} tasks</small></div>

                    {focusTask && horizon === "day" && (
                      <article className="focus-card">
                        <div className="focus-top">
                          <div><span className="focus-label"><Zap size={13} /> FOCUS NEXT</span><h3>{focusTask.title}</h3><p>{focusTask.steps.find((step) => !step.done)?.title ?? "Everything is complete"}</p></div>
                          <div className="focus-timer"><strong>{timerLabel}</strong><small>focus timer</small></div>
                        </div>
                        <div className="focus-bottom">
                          <div className="mini-progress"><span style={{ width: `${taskProgress(focusTask)}%` }} /></div>
                          <span>{taskProgress(focusTask)}%</span>
                          <button onClick={() => setFocusRunning((running) => !running)} type="button">{focusRunning ? <Pause size={15} /> : <Play size={15} fill="currentColor" />} {focusRunning ? "Pause" : "Start focus"}</button>
                        </div>
                      </article>
                    )}

                    <div className="task-list">
                      {visibleTasks.map((task) => {
                        const progress = taskProgress(task);
                        const expanded = expandedId === task.id;
                        const totalMinutes = task.steps.reduce((sum, step) => sum + step.minutes, 0);
                        return (
                          <article className={`task-card ${progress === 100 ? "complete" : ""}`} key={task.id}>
                            <button className="task-summary" onClick={() => setExpandedId(expanded ? null : task.id)} type="button" aria-expanded={expanded}>
                              <span className={`task-kind ${task.kind}`}><span>{task.kind === "errand" ? <Route size={16} /> : task.kind === "admin" ? <CalendarDays size={16} /> : <ListTodo size={16} />}</span></span>
                              <span className="task-copy"><strong>{task.title}</strong><small><Clock3 size={13} /> {task.when} · {formatMinutes(totalMinutes)} · {task.steps.length} steps</small></span>
                              <span className="task-progress-copy"><strong>{progress}%</strong><span className="mini-progress"><span style={{ width: `${progress}%` }} /></span></span>
                              <ChevronDown className={expanded ? "rotate" : ""} size={18} />
                            </button>
                            {expanded && (
                              <div className="step-list">
                                {task.steps.map((step, index) => (
                                  <button className={step.done ? "step done" : "step"} onClick={() => completeStep(task.id, step.id)} type="button" key={step.id}>
                                    <span className="step-line">{index < task.steps.length - 1 && <i />}{step.done ? <Check size={14} /> : <Circle size={14} />}</span>
                                    <span><strong>{step.title}</strong><small>{step.minutes} min</small></span>
                                  </button>
                                ))}
                              </div>
                            )}
                          </article>
                        );
                      })}
                    </div>
                  </section>

                  <aside className="right-column">
                    <section className="pipeline-card">
                      <div className="card-heading"><div><span className="card-icon"><Route size={17} /></span><div><h3>Errand pipeline</h3><p>One route, fewer context switches</p></div></div><button onClick={() => setView("pipeline")} aria-label="Open pipelines" type="button"><ArrowRight size={17} /></button></div>
                      {errandTasks.length ? (
                        <div className="route-plan">
                          <div className="route-time"><Route size={15} /><span><strong>North loop</strong><small>12:30–1:30 PM · saves ~25 min</small></span></div>
                          {errandTasks.map((task, index) => (
                            <div className="route-stop" key={task.id}><span>{index + 1}</span><div><strong>{task.title}</strong><small>{task.steps.find((step) => !step.done)?.title ?? "Complete"}</small></div></div>
                          ))}
                        </div>
                      ) : <p className="empty-copy">No errands are waiting. Add one and it will be routed here.</p>}
                    </section>

                    <section className="balance-card">
                      <div className="card-heading"><div><span className="card-icon warm"><BarChart3 size={17} /></span><div><h3>Today’s balance</h3><p>Keep a little breathing room</p></div></div></div>
                      <div className="balance-bar"><span className="work-bar" style={{ width: "58%" }} /><span className="personal-bar" style={{ width: "27%" }} /><span className="open-bar" style={{ width: "15%" }} /></div>
                      <div className="balance-legend"><span><i className="work-dot" /> Work 4h 20m</span><span><i className="personal-dot" /> Personal 2h</span><span><i /> Open 1h 10m</span></div>
                    </section>

                    <blockquote>“A useful plan leaves room for the day to be human.”<span>Flowday note</span></blockquote>
                  </aside>
                </div>
              ) : (
                <section className="empty-state"><span><Sparkles size={25} /></span><h2>This space is wide open</h2><p>Add an outcome and Flowday will compose the next few steps for your {horizon}.</p><button onClick={() => setComposerOpen(true)} type="button"><Plus size={16} /> Add the first task</button></section>
              )}
            </>
          )}

          {view === "pipeline" && <PipelineView tasks={tasks} setView={setView} />}
          {view === "insights" && <InsightsView tasks={tasks} />}
        </div>
      </section>

      <nav className="mobile-nav" aria-label="Mobile navigation">
        <button className={view === "plan" ? "active" : ""} onClick={() => setView("plan")} type="button"><Home size={19} /><span>Today</span></button>
        <button onClick={() => setArea(area === "work" ? "personal" : "work")} type="button">{area === "work" ? <BriefcaseBusiness size={19} /> : <UserRound size={19} />}<span>{area === "work" ? "Work" : "Personal"}</span></button>
        <button className="mobile-add" onClick={() => setComposerOpen(true)} aria-label="Add a task" type="button"><Plus size={23} /></button>
        <button className={view === "pipeline" ? "active" : ""} onClick={() => setView("pipeline")} type="button"><Route size={19} /><span>Pipeline</span></button>
        <button onClick={() => setSyncOpen(true)} type="button"><Wifi size={19} /><span>Sync</span></button>
      </nav>

      {composerOpen && (
        <div className="modal-backdrop" role="presentation" onMouseDown={() => setComposerOpen(false)}>
          <section className="composer-modal" role="dialog" aria-modal="true" aria-labelledby="composer-title" onMouseDown={(event) => event.stopPropagation()}>
            <div className="modal-title"><div><span><Sparkles size={18} /></span><div><p>LOCAL TASK COMPOSER</p><h2 id="composer-title">What would you like to move forward?</h2></div></div><button onClick={() => setComposerOpen(false)} aria-label="Close" type="button"><X size={19} /></button></div>
            <textarea autoFocus value={draft} onChange={(event) => setDraft(event.target.value)} placeholder="For example: Prepare the quarterly roadmap, or pick up groceries and return a package…" />
            <div className="composer-options">
              <div><span>Space</span><button className={area === "work" ? "active" : ""} onClick={() => setArea("work")} type="button"><span className="space-dot work-dot" /> Work</button><button className={area === "personal" ? "active" : ""} onClick={() => setArea("personal")} type="button"><span className="space-dot personal-dot" /> Personal</button></div>
              <div><span>Plan for</span>{HORIZONS.map((item) => <button className={horizon === item.id ? "active" : ""} onClick={() => setHorizon(item.id)} type="button" key={item.id}>{item.label}</button>)}</div>
            </div>
            <div className="modal-hint"><GitBranch size={16} /><span>Flowday will create a short sequence, estimate each step, and group related errands.</span></div>
            <div className="modal-actions"><button className="text-button" onClick={() => setComposerOpen(false)} type="button">Cancel</button><button className="primary-button" onClick={() => addTask()} disabled={!draft.trim()} type="button"><Sparkles size={16} /> Compose task</button></div>
          </section>
        </div>
      )}

      {voiceOpen && (
        <div className="voice-panel" role="dialog" aria-modal="true" aria-labelledby="voice-title">
          <div className="voice-head"><div><span className="voice-avatar"><Sparkles size={18} /></span><div><h2 id="voice-title">Plan with Flowday</h2><small><i /> Local planning assistant</small></div></div><button onClick={() => { recognitionRef.current?.stop(); setVoiceOpen(false); }} aria-label="Close voice planner" type="button"><X size={19} /></button></div>
          <div className="chat-body">
            <div className="assistant-message">{voiceReply}</div>
            {voiceMessage && <div className="user-message">{voiceMessage}</div>}
            <div className={`voice-orb ${listening ? "listening" : ""}`}><button onClick={listening ? () => recognitionRef.current?.stop() : listen} type="button">{listening ? <Square size={22} fill="currentColor" /> : <Mic size={24} />}</button><span>{listening ? "Listening on device…" : "Tap to speak"}</span></div>
          </div>
          <div className="chat-input"><input value={voiceMessage} onChange={(event) => setVoiceMessage(event.target.value)} onKeyDown={(event) => { if (event.key === "Enter") sendVoicePlan(); }} placeholder="Or type what you need to do…" /><button onClick={sendVoicePlan} disabled={!voiceMessage.trim()} aria-label="Send task" type="button"><Send size={17} /></button></div>
          <p className="voice-footnote"><Zap size={12} /> Task decomposition runs locally; no plan is sent to an AI server.</p>
        </div>
      )}

      {syncOpen && (
        <div className="modal-backdrop" role="presentation" onMouseDown={() => setSyncOpen(false)}>
          <section className="sync-modal" role="dialog" aria-modal="true" aria-labelledby="sync-title" onMouseDown={(event) => event.stopPropagation()}>
            <div className="modal-title">
              <div><span><ShieldCheck size={19} /></span><div><p>NO-CLOUD DEVICE SYNC</p><h2 id="sync-title">Move your plan directly between phones</h2></div></div>
              <button onClick={() => setSyncOpen(false)} aria-label="Close local sync" type="button"><X size={19} /></button>
            </div>
            <p className="sync-intro">Flowday encrypts a small capsule on this phone. Choose Quick Share or another nearby transfer; Flowday never uploads the file or the pairing code.</p>
            <div className="sync-grid">
              <section>
                <span className="sync-step">1</span>
                <h3>Send this phone’s plan</h3>
                <p>Create an encrypted capsule and send it directly to your other phone.</p>
                <button className="sync-action" onClick={shareSyncCapsule} disabled={syncBusy} type="button"><Share2 size={17} /> Create &amp; share capsule</button>
                {syncCode && <div className="pairing-code"><small>PAIRING CODE</small><strong>{syncCode.slice(0, 4)} {syncCode.slice(4)}</strong><span>Read this from the screen—do not send it with the file.</span></div>}
              </section>
              <section>
                <span className="sync-step">2</span>
                <h3>Merge on this phone</h3>
                <p>Open a capsule received from the other phone, then enter its 8-digit code.</p>
                <input
                  ref={syncFileRef}
                  className="sync-file"
                  type="file"
                  accept=".flowday,application/vnd.flowday.sync+json,application/json"
                  onChange={async (event) => {
                    const file = event.target.files?.[0];
                    if (!file) return;
                    if (file.size > 5_000_000) {
                      setSyncStatus("That file is too large to be a Flowday capsule.");
                      return;
                    }
                    setSyncCapsule(await file.text());
                    setSyncStatus("Capsule selected. Enter the code shown on the sending phone.");
                    event.target.value = "";
                  }}
                />
                <button className="sync-file-button" onClick={() => syncFileRef.current?.click()} type="button">{syncCapsule ? "Capsule selected ✓" : "Choose .flowday file"}</button>
                <input className="code-input" inputMode="numeric" maxLength={8} value={syncImportCode} onChange={(event) => setSyncImportCode(event.target.value.replace(/\D/g, ""))} placeholder="8-digit code" aria-label="Pairing code" />
                <button className="sync-action" onClick={importSyncCapsule} disabled={syncBusy || !syncCapsule || syncImportCode.length !== 8} type="button"><ShieldCheck size={17} /> Unlock &amp; merge</button>
              </section>
            </div>
            <div className="sync-status"><Wifi size={16} /><span>{syncStatus}</span></div>
            <p className="sync-roundtrip"><strong>To make both phones identical:</strong> after phone B merges, create a new capsule on B and send it back to phone A. Flowday resolves each task and step by its latest edit.</p>
          </section>
        </div>
      )}
    </main>
  );
}

function PipelineView({ tasks, setView }: { tasks: Task[]; setView: (view: View) => void }) {
  const active = tasks.filter((task) => task.steps.some((step) => !step.done));
  const lanes = Array.from(new Set(active.map((task) => task.lane)));
  return (
    <section className="full-view">
      <div className="full-view-head"><div><p className="eyebrow">SMART SEQUENCING</p><h1>Work in streams, not a pile.</h1><p>Independent tasks can move in parallel. Dependent steps stay in a clear sequence.</p></div><button onClick={() => setView("plan")} type="button"><ArrowRight size={16} /> Back to today</button></div>
      <div className="pipeline-summary"><div><Route size={20} /><span><strong>{lanes.length} active lanes</strong><small>{active.length} outcomes moving</small></span></div><div><Zap size={20} /><span><strong>~45 minutes saved</strong><small>from grouped errands and batching</small></span></div><div><Clock3 size={20} /><span><strong>Next handoff at 11:15</strong><small>launch brief → design review</small></span></div></div>
      <div className="kanban">
        {lanes.map((lane, laneIndex) => (
          <section className="lane" key={lane}>
            <header><span style={{ background: laneIndex % 2 ? "#f2a36b" : "#6671de" }} /><div><h2>{lane}</h2><small>{active.filter((task) => task.lane === lane).length} tasks</small></div></header>
            {active.filter((task) => task.lane === lane).map((task) => (
              <article key={task.id}><div><span className={`space-dot ${task.area === "work" ? "work-dot" : "personal-dot"}`} /><small>{task.area}</small></div><h3>{task.title}</h3><p>{task.steps.find((step) => !step.done)?.title}</p><div className="mini-progress"><span style={{ width: `${taskProgress(task)}%` }} /></div><footer><span>{taskProgress(task)}%</span><span>{task.when}</span></footer></article>
            ))}
          </section>
        ))}
      </div>
    </section>
  );
}

function InsightsView({ tasks }: { tasks: Task[] }) {
  const completeTasks = tasks.filter((task) => taskProgress(task) === 100).length;
  const completedMinutes = tasks.flatMap((task) => task.steps).filter((step) => step.done).reduce((sum, step) => sum + step.minutes, 0);
  return (
    <section className="full-view">
      <div className="full-view-head"><div><p className="eyebrow">A GENTLE REVIEW</p><h1>Your time is becoming visible.</h1><p>Use patterns as clues, not grades. The goal is a plan you can trust.</p></div></div>
      <div className="insight-grid">
        <article className="hero-insight"><p>THIS WEEK</p><strong>{formatMinutes(completedMinutes)}</strong><span>of intentional progress</span><div className="week-bars">{[42, 68, 81, 54, 73, 28, 16].map((height, index) => <i key={index} style={{ height: `${height}%` }}><small>{["M", "T", "W", "T", "F", "S", "S"][index]}</small></i>)}</div></article>
        <article><span className="card-icon"><Check size={18} /></span><strong>{completeTasks}</strong><h3>outcomes completed</h3><p>Small steps are closing loops without creating a crowded day.</p></article>
        <article><span className="card-icon warm"><GitBranch size={18} /></span><strong>72%</strong><h3>plan reliability</h3><p>Your daily plan has been realistic on five of the last seven days.</p></article>
        <article className="wide-insight"><div><p>BEST PATTERN</p><h2>Your strongest focus window begins around 9:00 AM.</h2><span>Protect the first 90 minutes for work that needs judgment; batch messages after.</span></div><Zap size={44} /></article>
      </div>
    </section>
  );
}
