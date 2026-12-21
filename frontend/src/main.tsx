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
  Layers,
  ChevronRight,
  LockKeyhole,
  X,
} from "lucide-react";
import { api, cache, useData, go, label, initials, type Person } from "./api";
import { Button, Loading, ErrorBox } from "./ui";
import { TicketList, NewTicket, TicketDetail } from "./Tickets";
import { Knowledge, People, Policies, Profile, HistoryPage } from "./Workspace";
import "./styles.css";
const Insights = lazy(() => import("./Insights"));
function Brand() {
  return (
    <div className="flex gap-2.5 items-center text-[22px] tracking-tight font-bold">
      <div className="grid place-items-center size-9 rounded-xl bg-teal-300 text-teal-950">
        <Layers size={23} strokeWidth={2.5} />
      </div>
      ResolveAI
    </div>
  );
}
function Login() {
  const [error, setError] = useState<Error | null>(null),
    [busy, setBusy] = useState(false);
  return (
    <div className="login min-h-dvh grid place-items-center p-5">
      <div className="w-full max-w-[410px]">
        <div className="text-white mb-8 flex justify-center">
          <Brand />
        </div>
        <div className="bg-white rounded-2xl shadow-xl p-7 sm:p-9">
          <h1>Welcome back</h1>
          <p className="text-slate-500 mt-2 mb-7">
            Sign in to your IT service desk.
          </p>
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
            <Button disabled={busy}>
              {busy ? "Signing in…" : "Sign in"}
              <ChevronRight />
            </Button>
          </form>
        </div>
        <div className="flex justify-center items-center gap-2 text-slate-300 text-xs mt-6">
          <LockKeyhole size={14} />
          Authorized employees and support staff
        </div>
      </div>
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
    <div>
      {open && (
        <button
          className="fixed inset-0 z-20 bg-slate-900/35 lg:hidden"
          aria-label="Dismiss navigation"
          onClick={() => setOpen(false)}
        />
      )}
      <aside className={open ? "flex" : "hidden lg:flex"}>
        <div className="flex justify-between px-3 items-center">
          <Brand />
          <button
            className="lg:hidden"
            aria-label="Close navigation"
            onClick={() => setOpen(false)}
          >
            <X />
          </button>
        </div>
        <nav className="mt-10 space-y-1">
          {links.map(
            ([path, name, Icon, allowed], i) =>
              allowed && (
                <div key={path}>
                  {(i === 0 || i === (admin ? 4 : staff ? 5 : 7)) && (
                    <div className="nav-label">
                      {i === 0
                        ? "Workspace"
                        : admin
                          ? "Administration"
                          : "Settings"}
                    </div>
                  )}
                  <a
                    href={"#" + path}
                    onClick={() => setOpen(false)}
                    aria-current={active[0] === path ? "page" : undefined}
                  >
                    <Icon size={18} />
                    {name}
                  </a>
                </div>
              ),
          )}
        </nav>
        <div className="mt-auto pt-6">
          <div className="border-t border-white/10 pt-5 px-2 flex gap-2 items-center">
            <a
              className="flex gap-2 items-center min-w-0 flex-1"
              href="#profile"
            >
              <span className="avatar">{initials(user.name)}</span>
              <div className="min-w-0">
                <div className="font-semibold truncate">{user.name}</div>
                <div className="text-xs text-slate-400">{label(user.role)}</div>
              </div>
            </a>
            <button aria-label="Sign out" title="Sign out" onClick={logout}>
              <LogOut size={17} />
            </button>
          </div>
        </div>
      </aside>
      <div className="lg:ml-[236px]">
        <header className="bg-white border-b flex items-center justify-between px-5 sm:px-9 h-[70px]">
          <div className="flex gap-3 items-center text-slate-500">
            <button
              className="lg:hidden"
              aria-label="Menu"
              onClick={() => setOpen(true)}
            >
              <Menu />
            </button>
            <span className="hidden sm:inline">Service desk</span>
            <ChevronRight size={14} className="hidden sm:block" />
            <b className="text-slate-800">{active[1]}</b>
          </div>
          <Button onClick={() => go("tickets/new")}>
            <Plus />
            New ticket
          </Button>
        </header>
        <main className="max-w-[1460px] mx-auto p-5 sm:p-8 xl:p-10" key={hash}>
          <Suspense fallback={<Loading />}>
            {active[0] === "tickets" ? (
              id === "new" ? (
                <NewTicket />
              ) : id ? (
                <TicketDetail id={id} user={user} />
              ) : (
                <TicketList staff={staff} />
              )
            ) : active[0] === "knowledge" ? (
              <Knowledge staff={staff} />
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
