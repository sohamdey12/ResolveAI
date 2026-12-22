import { useEffect, useState } from "react";
import { ReviewSource } from "./Assistance";
import { BookOpen, Plus, ArrowRight } from "lucide-react";
import {
  categories,
  date,
  label,
  useData,
  useSave,
  formData,
  type Article,
  type Person,
} from "../lib/api";
import {
  Badge,
  Button,
  Confirm,
  Empty,
  ErrorBox,
  Loading,
  Modal,
  Options,
  PageTitle,
  Pager,
} from "../components/shared";

export function Knowledge({
  staff,
  articleId,
}: {
  staff: boolean;
  articleId?: number;
}) {
  const [q, search] = useState(""),
    [state, filter] = useState(""),
    [current, select] = useState<Article>(),
    [editing, edit] = useState(false);
  const { data, error } = useData<Article[]>("/articles");
  useEffect(() => {
    if (articleId && data) select(data.find((a) => a.id === articleId));
  }, [articleId, data]);
  const close = () => {
    if (articleId) location.hash = "knowledge";
    select(undefined);
    edit(false);
  };
  const save = useSave(close);
  const shown = data?.filter(
    (a) =>
      (!state || a.state === state) &&
      [a.title, a.body, a.category]
        .join(" ")
        .toLowerCase()
        .includes(q.toLowerCase()),
  );
  return (
    <>
      <PageTitle
        title="Knowledge base"
        desc="Browse troubleshooting guides and support procedures."
      >
        {staff && (
          <Button
            onClick={() => {
              save.reset();
              edit(true);
            }}
          >
            <Plus />
            New article
          </Button>
        )}
      </PageTitle>
      <a href="#assistant/search" className="link mb-4">
        Search by meaning with AI
      </a>
      <div className="flex gap-3 mb-5">
        <input
          type="search"
          aria-label="Search articles"
          value={q}
          placeholder="Search articles"
          onChange={(e) => search(e.target.value)}
        />
        {staff && (
          <select
            className="w-40"
            aria-label="Article state"
            onChange={(e) => filter(e.target.value)}
          >
            <option value="">All states</option>
            <Options items={["PUBLISHED", "DRAFT", "ARCHIVED"]} />
          </select>
        )}
      </div>
      {error ? (
        <ErrorBox error={error} />
      ) : !shown ? (
        <Loading />
      ) : !shown.length ? (
        <Empty>No matching articles.</Empty>
      ) : (
        <div className="grid sm:grid-cols-2 xl:grid-cols-3 gap-4">
          {shown.map((a) => (
            <button
              key={a.id}
              className="panel knowledge-card"
              onClick={() => {
                save.reset();
                select(a);
              }}
            >
              <div className="flex justify-between items-center gap-2">
                <span className="knowledge-symbol">
                  <BookOpen size={20} />
                </span>
                <Badge value={a.state} />
              </div>
              <h2>{a.title}</h2>
              <p className="line-clamp-3 text-slate-500">{a.body}</p>
              <div className="text-xs text-slate-500 flex justify-between">
                {label(a.category)} · {date(a.updatedAt)}
                <ArrowRight size={16} />
              </div>
            </button>
          ))}
        </div>
      )}
      {editing ? (
        <Modal title={current ? "Edit article" : "New article"} close={close}>
          <form
            onSubmit={(e) => {
              e.preventDefault();
              save.mutate({
                path: current ? "/articles/" + current.id : "/articles",
                method: current ? "PUT" : "POST",
                data: {
                  ...formData(e.currentTarget),
                  version: current?.version,
                },
              });
            }}
          >
            <label>
              Title
              <input
                required
                maxLength={160}
                name="title"
                defaultValue={current?.title}
              />
            </label>
            <label>
              Category
              <select name="category" defaultValue={current?.category}>
                <Options items={categories} />
              </select>
            </label>
            <label>
              Article content
              <textarea
                required
                maxLength={30000}
                rows={9}
                name="body"
                defaultValue={current?.body}
              />
            </label>
            <label>
              Visibility
              <select name="state" defaultValue={current?.state}>
                <Options items={["DRAFT", "PUBLISHED", "ARCHIVED"]} />
              </select>
            </label>
            <ErrorBox error={save.error} />
            <Button disabled={save.isPending}>Save article</Button>
          </form>
        </Modal>
      ) : (
        current && (
          <Modal title={current.title} close={close}>
            <p className="text-slate-500 text-xs mb-5">
              {current.author} · {date(current.updatedAt)}
            </p>
            <p className="prose-text">{current.body}</p>
            {staff && current.state === "PUBLISHED" && (
              <ReviewSource article={current} />
            )}
            {staff && (
              <Button className="mt-6" onClick={() => edit(true)}>
                Edit article
              </Button>
            )}
          </Modal>
        )
      )}
    </>
  );
}

export function People({ user }: { user: Person }) {
  const { data, error } = useData<Person[]>("/users");
  const [open, set] = useState<Person | null | undefined>();
  const close = () => set(undefined);
  const save = useSave(close);
  const [pending, confirm] = useState<Record<string, string>>();
  function submit(f: Record<string, string>) {
    save.mutate({
      path: open ? "/users/" + open.id : "/users",
      method: open ? "PUT" : "POST",
      data: open
        ? { ...f, active: f.active === "true", version: open.version }
        : f,
    });
    confirm(undefined);
  }
  return (
    <>
      <PageTitle
        title="Users"
        desc="Manage accounts and service desk permissions."
      >
        <Button
          onClick={() => {
            set(null);
            save.reset();
          }}
        >
          <Plus />
          Add user
        </Button>
      </PageTitle>
      {error ? (
        <ErrorBox error={error} />
      ) : !data ? (
        <Loading />
      ) : (
        <section className="panel overflow-auto">
          <table>
            <thead>
              <tr>
                <th>Name</th>
                <th>Email</th>
                <th>Role</th>
                <th>Account</th>
                <th />
              </tr>
            </thead>
            <tbody>
              {data.map((p) => (
                <tr key={p.id}>
                  <td>
                    <b>{p.name}</b>
                  </td>
                  <td>{p.email}</td>
                  <td>{label(p.role)}</td>
                  <td>
                    <Badge value={p.active ? "ACTIVE" : "DISABLED"} />
                  </td>
                  <td>
                    {p.id === user.id ? (
                      <a className="link" href="#profile">
                        My profile
                      </a>
                    ) : (
                      <Button
                        size="sm"
                        variant="outline"
                        onClick={() => {
                          set(p);
                          save.reset();
                        }}
                      >
                        Manage
                      </Button>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </section>
      )}
      {open !== undefined && (
        <Modal title={open ? "Manage " + open.name : "Add user"} close={close}>
          <form
            onSubmit={(e) => {
              e.preventDefault();
              const f = formData(e.currentTarget);
              if (open) confirm(f);
              else submit(f);
            }}
          >
            {!open && (
              <>
                <label>
                  Full name
                  <input required name="name" maxLength={80} />
                </label>
                <label>
                  Work email
                  <input required type="email" name="email" maxLength={180} />
                </label>
              </>
            )}
            <label>
              Role
              <select name="role" defaultValue={open?.role}>
                <Options items={["EMPLOYEE", "ENGINEER", "ADMIN"]} />
              </select>
            </label>
            {open && (
              <label>
                Account status
                <select name="active" defaultValue={String(open.active)}>
                  <option value="true">Active</option>
                  <option value="false">Disabled</option>
                </select>
              </label>
            )}
            <label>
              {open ? "Reset password (optional)" : "Initial password"}
              <input
                required={!open}
                type="password"
                autoComplete="new-password"
                name="password"
                minLength={12}
                placeholder="At least 12 characters"
              />
            </label>
            <ErrorBox error={save.error} />
            <Button disabled={save.isPending}>
              {open ? "Save changes" : "Create user"}
            </Button>
          </form>
          {pending && (
            <Modal
              title="Update this account?"
              close={() => confirm(undefined)}
            >
              <p className="mb-5">
                This will sign {open?.name} out and set their role to{" "}
                {label(pending.role)}. The account will be{" "}
                {pending.active === "true" ? "active" : "disabled"}.
              </p>
              <Button onClick={() => submit(pending)}>Confirm</Button>
            </Modal>
          )}
        </Modal>
      )}
    </>
  );
}

export function Profile({ user }: { user: Person }) {
  const [saved, set] = useState(false);
  const save = useSave(() => set(true));
  return (
    <div className="max-w-2xl">
      <PageTitle
        title="My profile"
        desc={user.email + " · " + label(user.role)}
      />
      <form
        className="panel p-6"
        onChange={() => set(false)}
        onSubmit={(e) => {
          e.preventDefault();
          save.mutate({
            path: "/me",
            method: "PUT",
            data: { ...formData(e.currentTarget), version: user.version },
          });
        }}
      >
        <label>
          Display name
          <input required name="name" maxLength={80} defaultValue={user.name} />
        </label>
        <h2>Change password</h2>
        <p className="text-slate-500">
          Leave blank to keep your password. Changing it signs you out on every
          device.
        </p>
        <label>
          Current password
          <input
            name="currentPassword"
            type="password"
            autoComplete="current-password"
          />
        </label>
        <label>
          New password
          <input
            name="password"
            type="password"
            autoComplete="new-password"
            minLength={12}
            placeholder="At least 12 characters"
          />
        </label>
        <ErrorBox error={save.error} />
        {saved && <p role="status">Profile saved.</p>}
        <Button disabled={save.isPending}>Save profile</Button>
      </form>
    </div>
  );
}

type Policy = { priority: string; hours: number; version: number };
function PolicyRow({ item, admin }: { item: Policy; admin: boolean }) {
  const [hours, set] = useState(String(item.hours));
  const save = useSave();
  return (
    <div className="flex items-center gap-4 justify-between flex-wrap p-5 border-b last:border-0">
      <Badge value={item.priority} />
      {admin ? (
        <div className="flex gap-3 items-center">
          <input
            className="w-24"
            type="number"
            aria-label={item.priority + " hours"}
            min={1}
            max={8760}
            value={hours}
            onChange={(e) => set(e.target.value)}
          />
          hours
          {Number(hours) !== item.hours && (
            <Confirm
              title="Update"
              action={() =>
                save.mutate({
                  method: "PUT",
                  path: "/policies/" + item.priority,
                  data: { hours: Number(hours), version: item.version },
                })
              }
            >
              Set the {item.priority.toLowerCase()} target to {hours} hours?
            </Confirm>
          )}
        </div>
      ) : (
        <b>{item.hours} hours</b>
      )}
      <ErrorBox error={save.error} />
    </div>
  );
}
export function Policies({ admin }: { admin: boolean }) {
  const { data, error } = useData<Policy[]>("/policies");
  return (
    <>
      <PageTitle
        title="SLA policies"
        desc="Targets run from creation in calendar hours. Changes apply to new and reprioritized tickets."
      />
      <section className="panel max-w-3xl">
        {error ? (
          <ErrorBox error={error} />
        ) : !data ? (
          <Loading />
        ) : (
          data.map((item) => (
            <PolicyRow
              key={item.priority + item.version}
              item={item}
              admin={admin}
            />
          ))
        )}
      </section>
    </>
  );
}
export function HistoryPage() {
  const [page, set] = useState(0);
  const { data, error } = useData<
    {
      id: number;
      actor: string;
      action: string;
      target: string;
      createdAt: string;
    }[]
  >("/audit?page=" + page);
  return (
    <>
      <PageTitle
        title="Audit log"
        desc="Business changes in reverse chronological order."
      />
      {error ? (
        <ErrorBox error={error} />
      ) : !data ? (
        <Loading />
      ) : (
        <section className="panel overflow-auto">
          <table>
            <thead>
              <tr>
                <th>Time</th>
                <th>Actor</th>
                <th>Action</th>
                <th>Record</th>
              </tr>
            </thead>
            <tbody>
              {data.map((e) => (
                <tr key={e.id}>
                  <td>{date(e.createdAt)}</td>
                  <td>{e.actor}</td>
                  <td>{label(e.action)}</td>
                  <td>{e.target}</td>
                </tr>
              ))}
            </tbody>
          </table>
          {!data.length && <Empty>No more entries.</Empty>}
          <Pager page={page} set={set} more={data.length === 30} />
        </section>
      )}
    </>
  );
}
