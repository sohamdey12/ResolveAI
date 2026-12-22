import { createRoot } from "react-dom/client";
import { useEffect, useState, lazy, Suspense } from "react";
import { QueryClientProvider } from "@tanstack/react-query";
import {
  BookOpen,
  LayoutDashboard,
  Ticket,
  ChartColumn,
  Users,
  History,
  UserCircle,
  LogOut,
  Timer,
  Menu,
  Plus,
  Headphones,
  Sparkles,
  Activity,
  ChevronRight,
  LockKeyhole,
  X,
} from "lucide-react";
import { api, cache, useData, go, label, initials, type Person } from "./lib/api";
import { Button, Loading, ErrorBox } from "./components/shared";
import "./styles.css";
const Insights = lazy(() => import("./features/Insights"));
const Assistant = lazy(() =>
  import("./features/Assistance").then((m) => ({ default: m.Assistant })),
);
const TicketList = lazy(() =>
  import("./features/Tickets").then((m) => ({ default: m.TicketList })),
);
const NewTicket = lazy(() =>
  import("./features/Tickets").then((m) => ({ default: m.NewTicket })),
);
const TicketDetail = lazy(() =>
  import("./features/Tickets").then((m) => ({ default: m.TicketDetail })),
);
const Knowledge = lazy(() =>
  import("./features/Workspace").then((m) => ({ default: m.Knowledge })),
);
const People = lazy(() =>
  import("./features/Workspace").then((m) => ({ default: m.People })),
);
const Policies = lazy(() =>
  import("./features/Workspace").then((m) => ({ default: m.Policies })),
);
const Profile = lazy(() =>
  import("./features/Workspace").then((m) => ({ default: m.Profile })),
);
const HistoryPage = lazy(() =>
  import("./features/Workspace").then((m) => ({ default: m.HistoryPage })),
);
function Brand() {
  return (
    <div className="brand">
      <span className="brand-mark" aria-hidden="true">
        <Headphones size={23} strokeWidth={2.35} />
      </span>
      <span>
        Resolve<span className="brand-accent">AI</span>
      </span>
    </div>
  );
}
function Login() {
  const [error, setError] = useState<Error | null>(null),
    [busy, setBusy] = useState(false);
  return (
    <div className="login">
      <section className="login-story" aria-label="About ResolveAI">
        <Brand />
        <div className="login-story-content">
          <div className="signal-art" aria-hidden="true">
            <span className="signal-ring ring-one" />
            <span className="signal-ring ring-two" />
            <span className="signal-ring ring-three" />
            <span className="signal-center">
              <Activity size={63} strokeWidth={1.5} />
            </span>
            <span className="signal-node node-one" />
            <span className="signal-node node-two" />
          </div>
          <h2>
            Better support.
            <br />
            Less friction.
          </h2>
          <p>
            Report issues, track resolutions and find helpful knowledge in one
            service desk.
          </p>
        </div>
        <div className="login-story-footer">
          <LockKeyhole size={15} /> Authorized employees and support staff
        </div>
      </section>
      <section className="login-form-side">
        <div className="login-form-wrap">
          <div className="lg:hidden mb-10">
            <Brand />
          </div>
          <div className="login-form-heading">
            <h1>Welcome back</h1>
            <p>Sign in to your IT service desk.</p>
          </div>
          <form
            onSubmit={async (e) => {
              e.preventDefault();
              setBusy(true);
              setError(null);
              const data = new FormData(e.currentTarget);
              try {
                await api(
                  "/login",
                  "POST",
                  new URLSearchParams({
                    email: String(data.get("email")),
                    password: String(data.get("password")),
                  }),
                );
                await cache.invalidateQueries();
              } catch (e) {
                setError(e as Error);
              } finally {
                setBusy(false);
              }
            }}
          >
            <label>
              Work email
              <input
                required
                type="email"
                name="email"
                autoComplete="username"
                placeholder="you@company.com"
              />
            </label>
            <label>
              Password
              <input
                required
                type="password"
                name="password"
                autoComplete="current-password"
                placeholder="Enter your password"
              />
            </label>
            <ErrorBox error={error} />
            <Button disabled={busy} className="login-submit">
              {busy ? "Signing in…" : "Sign in"}
              <ChevronRight />
            </Button>
          </form>
          <div className="login-security">
            <LockKeyhole size={14} /> Use your organization-issued credentials.
          </div>
        </div>
      </section>
    </div>
  );
}
function Shell({ user }: { user: Person }) {
  const [hash, setHash] = useState(location.hash),
    [open, setOpen] = useState(false);
  useEffect(() => {
    const change = () => {
      setHash(location.hash);
      window.scrollTo(0, 0);
      setOpen(false);
    };
    window.addEventListener("hashchange", change);
    return () => window.removeEventListener("hashchange", change);
  }, []);
  const [route, id] = hash.slice(1).split("/"),
    staff = user.role !== "EMPLOYEE",
    admin = user.role === "ADMIN";
  const links = [
    ["dashboard", "Dashboard", LayoutDashboard, true],
    ["tickets", staff ? "Tickets" : "My tickets", Ticket, true],
    ["knowledge", "Knowledge base", BookOpen, true],
    ["assistant", "AI assistant", Sparkles, true],
    ["reports", "Reports", ChartColumn, staff],
    ["users", "Users", Users, admin],
    ["sla", "SLA policies", Timer, staff],
    ["audit", "Audit log", History, admin],
    ["profile", "My profile", UserCircle, true],
  ] as const;
  const active =
    links.find(([path, , , allowed]) => path === route && allowed) ?? links[0];
  const logout = async () => {
    await api("/logout", "POST");
    cache.clear();
    go("dashboard");
    location.reload();
  };
  return (
    <div
      className="workspace-shell"
      onKeyDown={(event) => {
        if (event.key === "Escape" && open) setOpen(false);
      }}
    >
      <header className="workspace-header">
        <div className="workspace-top">
          <div className="flex items-center gap-3 min-w-0">
            <Button
              variant="ghost"
              size="icon"
              className="lg:hidden shrink-0"
              aria-label="Menu"
              aria-expanded={open}
              aria-controls="workspace-navigation"
              onClick={() => setOpen(!open)}
            >
              {open ? <X /> : <Menu />}
            </Button>
            <a
              href="#dashboard"
              className="brand-home"
              onClick={() => setOpen(false)}
              aria-label="ResolveAI home"
            >
              <Brand />
            </a>
            <span className="workspace-divider hidden sm:block" />
            <span className="hidden sm:inline text-sm text-slate-500">
              Service desk
            </span>
          </div>
          <div className="workspace-actions">
            <div className="workspace-account hidden md:flex">
              <span className="avatar">{initials(user.name)}</span>
              <div className="min-w-0">
                <div className="font-semibold truncate">{user.name}</div>
                <div className="text-xs text-slate-500">{label(user.role)}</div>
              </div>
            </div>
            <Button
              onClick={() => go("tickets/new")}
              className="new-ticket-action"
            >
              <Plus /> New ticket
            </Button>
          </div>
        </div>
        <nav
          id="workspace-navigation"
          aria-label="Workspace"
          className={"work-nav" + (open ? " is-open" : "")}
        >
          <div className="work-nav-inner">
            {links.map(
              ([path, name, Icon, allowed]) =>
                allowed && (
                  <a
                    key={path}
                    href={"#" + path}
                    onClick={() => setOpen(false)}
                    aria-current={active[0] === path ? "page" : undefined}
                  >
                    <Icon size={17} strokeWidth={1.9} /> {name}
                  </a>
                ),
            )}
            <button
              className="signout-action"
              aria-label="Sign out"
              title="Sign out"
              onClick={logout}
            >
              <LogOut size={17} /> <span>Sign out</span>
            </button>
          </div>
        </nav>
      </header>
      <main className="workspace-main" key={hash}>
        <Suspense fallback={<Loading />}>
          {active[0] === "tickets" ? (
            id === "new" ? (
              <NewTicket />
            ) : id ? (
              <TicketDetail id={id} user={user} />
            ) : (
              <TicketList staff={staff} />
            )
          ) : active[0] === "assistant" ? (
            <Assistant initial={id === "search" ? "search" : "ask"} />
          ) : active[0] === "knowledge" ? (
            <Knowledge staff={staff} articleId={Number(id)} />
          ) : active[0] === "users" ? (
            <People user={user} />
          ) : active[0] === "sla" ? (
            <Policies admin={admin} />
          ) : active[0] === "audit" ? (
            <HistoryPage />
          ) : active[0] === "profile" ? (
            <Profile user={user} />
          ) : (
            <Insights reports={active[0] === "reports"} user={user} />
          )}
        </Suspense>
      </main>
    </div>
  );
}
function App() {
  const { data, isLoading, error } = useData<Person | null>("/me");
  if (isLoading) return <Loading />;
  if (error)
    return (
      <div className="m-8">
        <ErrorBox error={error} />
        <Button onClick={() => location.reload()}>Try again</Button>
      </div>
    );
  return data ? <Shell user={data} /> : <Login />;
}
createRoot(document.getElementById("root")!).render(
  <QueryClientProvider client={cache}>
    <App />
  </QueryClientProvider>,
);
