import { useState, type ReactNode } from "react";
import "./assistance.css";
import { useMutation, useQuery } from "@tanstack/react-query";
import {
  BookOpen,
  ChevronRight,
  ListChecks,
  Search,
  Send,
  Sparkles,
  Trash2,
} from "lucide-react";
import {
  api,
  cache,
  date,
  label,
  useData,
  useSave,
  type Ticket,
  type Article,
  type categories,
  type priorities,
} from "../lib/api";
import {
  Badge,
  Button,
  Confirm,
  Empty,
  ErrorBox,
  Loading,
  Modal,
  PageTitle,
} from "../components/shared";

type Hit = {
  chunkId: number;
  articleId: number | null;
  ticketId: number | null;
  title: string;
  passage: string;
  similarity: number;
};
type Ref = Omit<Hit, "passage" | "similarity"> & { quote: string };
type Turn = { question: string; answer: string; citations: Ref[] };
type Fact = { id: number; status: string; dueAt: string; overdue: boolean };
type Answer = { lookup: string; tickets: Fact[] };
type Mode = "ask" | "lookup" | "search";
type Reply =
  | { mode: "ask"; value: Turn }
  | { mode: "lookup"; value: Answer }
  | { mode: "search"; value: Hit[] };
type Classification = {
  category: (typeof categories)[number];
  priority: (typeof priorities)[number];
  team: string;
  summary: string;
};
type Advice = { summary: string; resolution: string; similar: Hit[] };
type Source = {
  sourceId: number;
  articleId: number | null;
  ticketId: number | null;
  text: string | null;
  total: number;
  ready: number;
  failed: number;
};

function useEnabled() {
  return useData<{ enabled: boolean }>("/ai/status");
}
function Consent({
  children,
  run,
  busy,
  title,
}: {
  children: ReactNode;
  run: () => void;
  busy: boolean;
  title: string;
}) {
  const [open, set] = useState(false);
  return (
    <>
      <Button
        type="button"
        variant="outline"
        disabled={busy}
        onClick={() => set(true)}
      >
        <Sparkles />
        {busy ? "Working…" : title}
      </Button>
      {open && (
        <Modal title="Review before sending" close={() => set(false)}>
          <div className="space-y-4">
            {children}
            <p className="text-sm text-slate-500">
              Use only fictional demo data. Remove personal information,
              credentials and confidential details before sending to Gemini.
            </p>
            <div className="flex gap-2 flex-wrap">
              <Button
                type="button"
                onClick={() => {
                  set(false);
                  run();
                }}
              >
                Confirm demo data
              </Button>
              <Button variant="ghost" type="button" onClick={() => set(false)}>
                Cancel
              </Button>
            </div>
          </div>
        </Modal>
      )}
    </>
  );
}
function Evidence({ hit }: { hit: Hit | Ref }) {
  return (
    <details className="ai-evidence">
      <summary>
        <BookOpen size={15} />
        <span className="flex-1">{hit.title}</span>
        <ChevronRight size={15} />
      </summary>
      <p className="prose-text mt-3">
        {"quote" in hit ? hit.quote : hit.passage}
      </p>
      <a
        className="link mt-2"
        href={
          hit.articleId
            ? "#knowledge/" + hit.articleId
            : "#tickets/" + hit.ticketId
        }
      >
        {hit.articleId ? "Open article" : "View incident #" + hit.ticketId} ·
        Passage {hit.chunkId}
      </a>
    </details>
  );
}
function Exchange({ turn }: { turn: Turn }) {
  return (
    <article className="ai-turn">
      <div className="ai-question">{turn.question}</div>
      <div className="flex gap-3 items-start">
        <Sparkles className="text-primary shrink-0 mt-1" size={17} />
        <div className="space-y-2 min-w-0 flex-1">
          <p className="prose-text">{turn.answer}</p>
          {turn.citations.map((c, i) => (
            <Evidence key={i} hit={c} />
          ))}
        </div>
      </div>
    </article>
  );
}
const modes = [
  ["ask", "Troubleshoot", Sparkles, "How do I reconnect to the company VPN?"],
  ["lookup", "Ticket lookup", ListChecks, "List my tickets"],
  ["search", "Semantic search", Search, "Lost access to a shared folder"],
] as const;
export function Assistant({ initial = "ask" }: { initial?: Mode }) {
  const [mode, select] = useState<Mode>(initial),
    [question, set] = useState(""),
    [demo, confirm] = useState(false);
  const status = useEnabled(),
    history = useData<Turn[]>("/ai/history");
  const clear = useSave(() => result.reset());
  const result = useMutation({
    mutationFn: async (): Promise<Reply> => {
      const body = { question: question.trim(), demo };
      if (mode === "lookup")
        return { mode, value: await api<Answer>("/ai/lookup", "POST", body) };
      if (mode === "search")
        return { mode, value: await api<Hit[]>("/ai/search", "POST", body) };
      return { mode, value: await api<Turn>("/ai/ask", "POST", body) };
    },
    onSuccess: async (reply) => {
      if (reply.mode === "ask" && reply.value.citations.length) {
        await cache.invalidateQueries({ queryKey: ["/ai/history"] });
        set("");
      }
    },
  });
  const reply = result.data;
  const selected = modes.find(([k]) => k === mode)!;
  const off = !status.data?.enabled;
  return (
    <div className="max-w-[940px] mx-auto">
      <PageTitle
        title="AI assistant"
        desc="Troubleshoot with reviewed sources or check your service requests."
      />
      <section className="panel p-4 sm:p-6 space-y-5">
        <div className="ai-tabs">
          {modes.map(([key, name, Icon]) => (
            <button
              key={key}
              disabled={result.isPending}
              aria-pressed={key === mode}
              onClick={() => {
                if (mode === key) return;
                select(key);
                confirm(false);
                set("");
                result.reset();
              }}
            >
              <Icon size={16} />
              {name}
            </button>
          ))}
        </div>
        {status.isLoading ? (
          <Loading />
        ) : off ? (
          <div className="ai-note">
            AI is unavailable.{" "}
            <a className="link" href="#knowledge">
              Browse the knowledge base
            </a>{" "}
            or{" "}
            <a className="link" href="#tickets">
              view your tickets
            </a>
            .
          </div>
        ) : (
          <>
            <div className="flex flex-wrap gap-2 items-center justify-between">
              <p className="text-slate-500 text-[13px]">
                {mode === "ask"
                  ? "The assistant remembers your last six sourced answers for up to 24 hours."
                  : mode === "lookup"
                    ? "Read-only access to ticket status, SLA deadlines and your personal list."
                    : "Search approved passages by meaning. Expand a result to see the source."}
              </p>
              {mode === "ask" && !!history.data?.length && (
                <Button
                  disabled={clear.isPending || result.isPending}
                  variant="ghost"
                  size="sm"
                  onClick={() =>
                    clear.mutate({ path: "/ai/history", method: "DELETE" })
                  }
                >
                  <Trash2 />
                  Clear chat
                </Button>
              )}
            </div>
            {mode === "ask" &&
              history.data?.map((turn, i) => <Exchange key={i} turn={turn} />)}
            {reply?.mode === "ask" && !reply.value.citations.length && (
              <Exchange turn={reply.value} />
            )}
            {reply?.mode === "search" &&
              (reply.value.length ? (
                reply.value.map((hit) => (
                  <Evidence hit={hit} key={hit.chunkId} />
                ))
              ) : (
                <Empty>
                  No matching approved passages. Try keyword search in Knowledge
                  base.
                </Empty>
              ))}
            {reply?.mode === "lookup" &&
              (reply.value.tickets.length ? (
                reply.value.tickets.map((t) => (
                  <a className="ai-fact" key={t.id} href={"#tickets/" + t.id}>
                    <strong>Ticket #{t.id}</strong>
                    <Badge value={t.status} />
                    <span className={t.overdue ? "text-red-700" : ""}>
                      {t.overdue ? "Overdue" : "SLA deadline"} · {date(t.dueAt)}
                    </span>
                    <ChevronRight size={16} />
                  </a>
                ))
              ) : (
                <Empty>No personal tickets found.</Empty>
              ))}
            {!reply &&
              !result.isPending &&
              (mode !== "ask" || !history.data?.length) && (
                <div className="ai-welcome">
                  <div className="ai-logo">
                    <Sparkles />
                  </div>
                  <h2>
                    {mode === "ask"
                      ? "What can we help you solve?"
                      : mode === "lookup"
                        ? "Which request would you like to check?"
                        : "What are you looking for?"}
                  </h2>
                  <button
                    className="ai-example"
                    onClick={() => set(selected[3])}
                  >
                    {selected[3]} <ChevronRight size={14} />
                  </button>
                </div>
              )}
            <ErrorBox error={result.error || clear.error || history.error} />
            <form
              className="space-y-3"
              onSubmit={(e) => {
                e.preventDefault();
                if (demo && question.trim() && !result.isPending)
                  result.mutate();
              }}
            >
              <textarea
                aria-label="Your question"
                maxLength={1200}
                placeholder={selected[3]}
                value={question}
                disabled={result.isPending}
                onChange={(e) => set(e.target.value)}
                required
              />
              <div className="flex flex-wrap gap-3 items-center justify-between">
                <label className="ai-check">
                  <input
                    type="checkbox"
                    checked={demo}
                    onChange={(e) => confirm(e.target.checked)}
                  />
                  Only fictional demo data will be sent to Gemini.
                </label>
                <Button
                  disabled={!demo || result.isPending || !question.trim()}
                >
                  <Send />
                  {result.isPending
                    ? "Working…"
                    : mode === "search"
                      ? "Search"
                      : "Ask assistant"}
                </Button>
              </div>
            </form>
          </>
        )}
        <ErrorBox error={status.error} />
      </section>
    </div>
  );
}

export function Classify({
  title,
  description,
  apply,
}: {
  title: string;
  description: string;
  apply: (c: Classification) => void;
}) {
  const status = useEnabled();
  const suggest = useMutation({
    mutationFn: () =>
      api<Classification>("/ai/classify", "POST", {
        title,
        description,
        demo: true,
      }),
  });
  const [applied, mark] = useState(false);
  if (!status.data?.enabled || !title?.trim() || !description?.trim())
    return null;
  const c = suggest.data;
  return (
    <div className="ai-note space-y-3">
      <Consent
        title="Suggest routing"
        busy={suggest.isPending}
        run={() => {
          mark(false);
          suggest.mutate();
        }}
      >
        Send this subject and description for classification? You decide which
        suggestions to apply.
      </Consent>
      <ErrorBox error={suggest.error} />
      {c && (
        <>
          <p>{c.summary}</p>
          <div className="flex gap-2 flex-wrap items-center">
            <Badge value={c.category} />
            <Badge value={c.priority} />
            <span>Suggested team · {label(c.team)}</span>
          </div>
          <Button
            type="button"
            size="sm"
            onClick={() => {
              apply(c);
              mark(true);
            }}
          >
            {applied ? "Applied to form" : "Apply category and priority"}
          </Button>
        </>
      )}
    </div>
  );
}
export function TicketPanel({
  ticket,
  admin,
  draft,
}: {
  ticket: Ticket;
  admin: boolean;
  draft?: (s: string) => void;
}) {
  const status = useEnabled();
  const ask = useMutation({
    mutationFn: () =>
      api<Advice>("/ai/tickets/" + ticket.id, "POST", {
        version: ticket.version,
        demo: true,
      }),
  });
  const a = ask.data;
  if (!status.data?.enabled) return null;
  return (
    <section className="panel p-5 space-y-4">
      <div className="flex justify-between items-center flex-wrap gap-3">
        <h2 className="flex gap-2 items-center">
          <Sparkles size={18} className="text-primary" />
          Ticket assistant
        </h2>
        <Consent
          title="Analyze ticket"
          busy={ask.isPending}
          run={() => ask.mutate()}
        >
          Send the subject, description, status and up to six recent comments or
          resolution entries to Gemini? Review any proposed steps before use.
        </Consent>
      </div>
      <ErrorBox error={ask.error} />
      {a && (
        <>
          <div className="ai-note space-y-2">
            <b>Summary</b>
            <p className="prose-text">{a.summary}</p>
            <b className="block">Suggested resolution · Review required</b>
            <p className="prose-text">{a.resolution}</p>
            {draft && (
              <Button
                type="button"
                variant="outline"
                onClick={() => draft(a.resolution)}
              >
                Review resolution draft
              </Button>
            )}
          </div>
          {!!a.similar.length && (
            <>
              <b>Similar resolved incidents</b>
              {a.similar.map((h) => (
                <Evidence key={h.chunkId} hit={h} />
              ))}
            </>
          )}
        </>
      )}
      {admin && ticket.resolvedAt && <ReviewSource ticket={ticket} />}
    </section>
  );
}

export function ReviewSource({
  ticket,
  article,
}: {
  ticket?: Ticket;
  article?: Article;
}) {
  const [summary, set] = useState("");
  const status = useEnabled();
  const sources = useQuery({
    queryKey: ["/ai/sources"],
    queryFn: () => api<Source[]>("/ai/sources"),
    refetchInterval: (q) =>
      q.state.data?.some((s) => s.ready < s.total && !s.failed) ? 5000 : false,
  });
  const change = useSave();
  const target = ticket ?? article!;
  const s = sources.data?.find((source) =>
    ticket ? source.ticketId === ticket.id : source.articleId === article!.id,
  );
  if (!status.data?.enabled && !s) return null;
  return (
    <div className="pt-4 mt-4 border-t space-y-3">
      <h3 className="font-semibold">
        {ticket ? "Approved resolution search" : "AI search index"}
      </h3>
      {s ? (
        <>
          <p className="text-slate-500">
            {s.failed
              ? "Indexing failed. Retry when the provider is available."
              : s.ready === s.total
                ? "Indexed for search"
                : "Indexing…"}{" "}
            · {s.ready}/{s.total} passages
          </p>
          {s.text && <p className="prose-text">{s.text}</p>}
          <div className="flex flex-wrap gap-2">
            {!!s.failed && (
              <Button
                variant="outline"
                onClick={() =>
                  change.mutate({
                    path: "/ai/sources/" + s.sourceId + "/retry",
                  })
                }
              >
                Retry indexing
              </Button>
            )}
            <Confirm
              title="Withdraw approval"
              action={() =>
                change.mutate({
                  method: "DELETE",
                  path: "/ai/sources/" + s.sourceId,
                })
              }
            >
              Remove indexed passages and chat answers that cite them?
            </Confirm>
          </div>
        </>
      ) : (
        sources.data && (
          <>
            {ticket && (
              <label>
                Reviewed issue and fix
                <textarea
                  value={summary}
                  onChange={(e) => set(e.target.value)}
                  placeholder="Write an anonymized summary for support staff. At least 20 characters."
                  maxLength={3000}
                />
              </label>
            )}
            <Consent
              title={ticket ? "Approve summary" : "Approve for AI search"}
              busy={
                change.isPending || (!!ticket && summary.trim().length < 20)
              }
              run={() =>
                change.mutate({
                  path: "/ai/sources",
                  data: {
                    kind: ticket ? "RESOLUTION" : "ARTICLE",
                    id: target.id,
                    version: target.version,
                    summary: ticket ? summary : undefined,
                    demo: true,
                  },
                })
              }
            >
              {ticket
                ? "Index only this reviewed summary for support staff?"
                : "Index this published article for all employees? Future edits require fresh approval."}
            </Consent>
          </>
        )
      )}
      <ErrorBox error={change.error || sources.error} />
    </div>
  );
}
