import { useState } from "react";
import { Classify, TicketPanel } from "./Assistance";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import {
  ArrowLeft,
  ArrowRight,
  Clock3,
  MessageSquare,
  Search,
  Send,
} from "lucide-react";
import {
  categories,
  priorities,
  states,
  date,
  go,
  label,
  useData,
  useSave,
  formData,
  type Ticket,
  type Results,
  type Person,
} from "../lib/api";
import {
  Button,
  ErrorBox,
  Loading,
  PageTitle,
  Options,
  Badge,
  Pager,
  Empty,
  Modal,
} from "../components/shared";

export function TicketList({
  staff,
  compact = false,
}: {
  staff: boolean;
  compact?: boolean;
}) {
  const [page, setPage] = useState(0),
    [filters, setFilters] = useState<Record<string, string>>({});
  const change = (k: string, v: string) => {
    setFilters({ ...filters, [k]: v });
    setPage(0);
  };
  const params = new URLSearchParams({ page: String(page) });
  for (const [k, v] of Object.entries(filters)) if (v) params.set(k, v);
  const { data, error, isLoading } = useData<Results>("/tickets?" + params);
  return (
    <>
      {!compact && (
        <PageTitle
          title={staff ? "Tickets" : "My tickets"}
          desc={
            staff
              ? "Manage requests across the service desk."
              : "Track your requests and follow up with support."
          }
        />
      )}
      <section className="panel">
        {compact ? (
          <div className="panel-title">
            <h2>Recent tickets</h2>
            <a href="#tickets" className="link">
              View all <ArrowRight size={15} />
            </a>
          </div>
        ) : (
          <div className="p-4 grid gap-3 sm:grid-cols-2 xl:flex border-b border-[#efedf4]">
            <div className="relative flex-1">
              <Search
                size={16}
                className="absolute top-3 left-3 text-slate-400"
              />
              <input
                aria-label="Search tickets"
                placeholder="Search title or ID"
                className="pl-9"
                value={filters.q ?? ""}
                onChange={(e) => change("q", e.target.value)}
              />
            </div>
            {(
              [
                ["status", states],
                ["priority", priorities],
                ["category", categories],
              ] as const
            ).map(([k, values]) => (
              <select
                key={k}
                aria-label={label(k)}
                className="xl:w-auto"
                onChange={(e) => change(k, e.target.value)}
              >
                <option value="">
                  All{" "}
                  {k === "status"
                    ? "statuses"
                    : k === "priority"
                      ? "priorities"
                      : "categories"}
                </option>
                <Options items={values} />
              </select>
            ))}
            <label className="check">
              <input
                type="checkbox"
                onChange={(e) => change("late", e.target.checked ? "true" : "")}
              />
              Overdue
            </label>
            {staff && (
              <label className="check">
                <input
                  type="checkbox"
                  onChange={(e) =>
                    change("mine", e.target.checked ? "true" : "")
                  }
                />
                Assigned to me
              </label>
            )}
          </div>
        )}
        <ErrorBox error={error} />
        {isLoading ? (
          <Loading />
        ) : (
          data &&
          (!data.items.length ? (
            <Empty>No tickets found.</Empty>
          ) : (
            <div className="overflow-auto">
              <table className="ticket-table">
                <thead>
                  <tr>
                    <th>Ticket</th>
                    <th>Status</th>
                    <th>Priority</th>
                    <th>Assignee</th>
                    <th>{compact ? "Updated" : "SLA deadline"}</th>
                  </tr>
                </thead>
                <tbody>
                  {data.items.slice(0, compact ? 5 : 10).map((t) => (
                    <tr
                      key={t.id}
                      onClick={() => go("tickets/" + t.id)}
                      className="cursor-pointer hover:bg-slate-50"
                    >
                      <td>
                        <a
                          className="font-semibold hover:text-primary"
                          href={"#tickets/" + t.id}
                        >
                          <span className="text-slate-400 mr-3">#{t.id}</span>
                          {t.title}
                        </a>
                      </td>
                      <td>
                        <Badge value={t.status} />
                      </td>
                      <td>
                        <Badge value={t.priority} />
                      </td>
                      <td>{t.assignee ?? "Unassigned"}</td>
                      <td
                        className={!compact && t.overdue ? "text-red-700" : ""}
                      >
                        {date(compact ? t.updatedAt : t.dueAt)}
                        {!compact && t.overdue ? " · Overdue" : ""}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          ))
        )}
        {!compact && data && (
          <Pager
            page={page}
            set={setPage}
            more={data.total > (page + 1) * 10}
          />
        )}
      </section>
    </>
  );
}

const createSchema = z.object({
  title: z.string().trim().min(1, "Enter a title").max(160),
  description: z.string().trim().min(1, "Describe the issue").max(8000),
  category: z.enum(categories),
  priority: z.enum(priorities),
});
export function NewTicket() {
  const {
    register,
    watch,
    setValue,
    handleSubmit,
    formState: { errors },
  } = useForm({
    resolver: zodResolver(createSchema),
    defaultValues: { category: "SOFTWARE", priority: "MEDIUM" },
  });
  const save = useSave<Ticket>((t) => go("tickets/" + t.id));
  const [title, description] = watch(["title", "description"]);
  return (
    <div className="max-w-3xl mx-auto">
      <PageTitle
        title="New ticket"
        desc="Tell the support team what happened and who is affected."
      />
      <form
        className="panel p-6"
        onSubmit={handleSubmit((data) =>
          save.mutate({ path: "/tickets", data }),
        )}
      >
        <label>
          Subject
          <input
            {...register("title")}
            placeholder="A short description of the problem"
            maxLength={160}
          />
          {errors.title?.message}
        </label>
        <div className="grid sm:grid-cols-2 gap-4">
          <label>
            Category
            <select {...register("category")}>
              <Options items={categories} />
            </select>
          </label>
          <label>
            Priority
            <select {...register("priority")}>
              <Options items={priorities} />
            </select>
          </label>
        </div>
        <label>
          Description
          <textarea
            rows={7}
            {...register("description")}
            placeholder="Include steps to reproduce the issue and any error messages. Omit passwords and sensitive information."
            maxLength={8000}
          />
          {errors.description?.message}
        </label>
        <Classify
          key={JSON.stringify([title, description])}
          title={title}
          description={description}
          apply={(c) => {
            setValue("category", c.category, { shouldDirty: true });
            setValue("priority", c.priority, { shouldDirty: true });
          }}
        />
        <ErrorBox error={save.error} />
        <div className="flex gap-3 justify-end">
          <Button variant="outline" type="button" onClick={() => go("tickets")}>
            Cancel
          </Button>
          <Button disabled={save.isPending}>Create ticket</Button>
        </div>
      </form>
    </div>
  );
}
type Detail = {
  ticket: Ticket;
  events: {
    id: number;
    kind: string;
    actor: string;
    body: string;
    createdAt: string;
  }[];
};
export function TicketDetail({ id, user }: { id: string; user: Person }) {
  const path = "/tickets/" + encodeURIComponent(id);
  const { data, error } = useData<Detail>(path);
  const [action, setAction] = useState(""),
    [draft, setDraft] = useState(""),
    [comment, setComment] = useState("");
  const save = useSave(() => {
    setAction("");
    setComment("");
  });
  const staff = user.role !== "EMPLOYEE";
  const engineers = useData<Pick<Person, "name" | "id">[]>("/engineers", staff);
  if (error) return <ErrorBox error={error} />;
  if (!data) return <Loading />;
  const { ticket: t, events } = data,
    admin = user.role === "ADMIN",
    manage = admin || t.assigneeId === user.id,
    owner = admin || user.id === t.ownerId;
  const closed = t.status === "CLOSED",
    resolved = t.status === "RESOLVED";
  const actions =
    t.status === "OPEN" && t.assigneeId && manage
      ? ["Start work"]
      : t.status === "IN_PROGRESS" && manage
        ? ["Resolve ticket"]
        : resolved && owner
          ? ["Reopen ticket", "Close ticket"]
          : [];
  return (
    <>
      <a href="#tickets" className="link mb-4">
        <ArrowLeft size={14} /> Tickets
      </a>
      <PageTitle
        title={"#" + t.id + " · " + t.title}
        desc={"Reported by " + t.owner + " · " + date(t.createdAt)}
      >
        <div className="flex gap-2">
          {actions.map((a) => (
            <Button
              key={a}
              variant={a.startsWith("Reopen") ? "outline" : "default"}
              onClick={() => {
                save.reset();
                setDraft("");
                setAction(a);
              }}
            >
              {a}
            </Button>
          ))}
        </div>
      </PageTitle>
      <div className="grid gap-5 xl:grid-cols-[1fr_320px] items-start">
        <div className="space-y-5 min-w-0">
          <section className="panel p-6 space-y-4">
            <div className="flex gap-2">
              <Badge value={t.status} />
              <Badge value={t.priority} />
              <Badge value={t.category} />
            </div>
            <p className="prose-text">{t.description}</p>
          </section>
          <TicketPanel
            key={t.version}
            ticket={t}
            admin={admin}
            draft={
              manage && t.status === "IN_PROGRESS"
                ? (text) => {
                    setDraft(text);
                    save.reset();
                    setAction("Resolve ticket");
                  }
                : undefined
            }
          />
          <section className="panel p-6">
            <h2 className="mb-5">Activity</h2>
            {!closed && (
              <form
                onSubmit={(e) => {
                  e.preventDefault();
                  save.mutate({
                    path: path + "/comments",
                    data: { body: comment },
                  });
                }}
              >
                <textarea
                  aria-label="Comment"
                  placeholder="Add a comment…"
                  value={comment}
                  onChange={(e) => setComment(e.target.value)}
                  required
                  maxLength={4000}
                />
                <Button
                  disabled={save.isPending || !comment.trim()}
                  className="justify-self-end"
                  size="sm"
                >
                  <Send />
                  Post comment
                </Button>
              </form>
            )}
            {!action && <ErrorBox error={save.error} />}
            {events.map((e) => (
              <div key={e.id} className="event-entry">
                <span className="event-symbol">
                  <MessageSquare size={16} />
                </span>
                <div>
                  <b>{e.actor}</b> · {label(e.kind)}{" "}
                  <span className="text-xs text-slate-500 ml-2">
                    {date(e.createdAt)}
                  </span>
                  <p className="prose-text mt-1">{e.body}</p>
                </div>
              </div>
            ))}
          </section>
        </div>
        <section className="panel p-5 space-y-4">
          <h2>Ticket details</h2>
          <div
            className={
              "rounded-xl p-4 border " +
              (t.overdue
                ? "border-red-200 bg-red-50"
                : "border-violet-100 bg-violet-50")
            }
          >
            <div className="flex gap-2 items-center mb-1">
              <Clock3 size={16} />
              {t.overdue
                ? "Overdue"
                : t.resolvedAt
                  ? Date.parse(t.resolvedAt) > Date.parse(t.dueAt)
                    ? "SLA missed"
                    : "SLA met"
                  : "Resolution due"}
            </div>
            <strong className={t.overdue ? "text-red-700" : ""}>
              {date(t.dueAt)}
            </strong>
          </div>
          {staff && !closed ? (
            <form
              key={t.version}
              onSubmit={(e) => {
                e.preventDefault();
                const f = formData(e.currentTarget);
                save.mutate({
                  path,
                  method: "PUT",
                  data: {
                    assigneeId: Number(f.assigneeId) || null,
                    priority: f.priority ?? t.priority,
                    category: f.category ?? t.category,
                    version: t.version,
                  },
                });
              }}
            >
              <label>
                Assignee
                <select
                  name="assigneeId"
                  defaultValue={t.assigneeId ?? ""}
                  key={engineers.data?.length}
                >
                  <option value="">Unassigned</option>
                  {engineers.data?.map((a) => (
                    <option key={a.id} value={a.id}>
                      {a.name}
                    </option>
                  ))}
                </select>
              </label>
              <label>
                Priority
                <select
                  disabled={resolved}
                  name="priority"
                  defaultValue={t.priority}
                >
                  <Options items={priorities} />
                </select>
              </label>
              <label>
                Category
                <select
                  disabled={resolved}
                  name="category"
                  defaultValue={t.category}
                >
                  <Options items={categories} />
                </select>
              </label>
              <ErrorBox error={engineers.error} />
              <Button
                variant="outline"
                disabled={save.isPending || !engineers.data}
              >
                Save details
              </Button>
            </form>
          ) : (
            <p>
              Assigned to <b>{t.assignee ?? "Unassigned"}</b>
            </p>
          )}
          {t.resolvedAt && (
            <p className="text-slate-500">Resolved {date(t.resolvedAt)}</p>
          )}
        </section>
      </div>
      {action && (
        <Modal title={action} close={() => setAction("")}>
          <form
            onSubmit={(e) => {
              e.preventDefault();
              const { note } = formData(e.currentTarget);
              save.mutate({
                path: path + "/status",
                data: {
                  note,
                  status: action.startsWith("Close")
                    ? "CLOSED"
                    : action.startsWith("Resolve")
                      ? "RESOLVED"
                      : "IN_PROGRESS",
                  version: t.version,
                },
              });
            }}
          >
            {action.startsWith("Re") ? (
              <label>
                {resolved ? "Reason for reopening" : "Resolution summary"}
                <textarea
                  required
                  name="note"
                  maxLength={4000}
                  rows={5}
                  defaultValue={draft}
                />
                {draft && (
                  <span>
                    Confirm only after verifying the fix and editing this draft
                    to describe what was done.
                  </span>
                )}
              </label>
            ) : (
              <p>
                {resolved
                  ? "Closing is final. This ticket cannot be reopened."
                  : "Move this ticket into progress?"}
              </p>
            )}
            <ErrorBox error={save.error} />
            <Button disabled={save.isPending}>Confirm</Button>
          </form>
        </Modal>
      )}
    </>
  );
}
