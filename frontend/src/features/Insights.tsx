import {
  AreaChart,
  Area,
  CartesianGrid,
  XAxis,
  YAxis,
  Tooltip,
  ResponsiveContainer,
  PieChart,
  Pie,
} from "recharts";
import {
  CheckCircle2,
  Clock3,
  Download,
  Ticket,
  TimerReset,
} from "lucide-react";
import { label, percent, useData, type Person, type Dashboard } from "../lib/api";
import { Button, PageTitle, Empty, Loading, ErrorBox } from "../components/shared";
import { TicketList } from "./Tickets";

type Breakdown = {
  label: string;
  total: number;
  overdue: number;
  completed: number;
  met: number;
};
type Analytics = {
  workload: {
    name: string;
    active: number;
    overdue: number;
    resolved: number;
  }[];
  priorities: Breakdown[];
  categories: Breakdown[];
};
function ReportTables() {
  const { data, error } = useData<Analytics>("/reports");
  if (error) return <ErrorBox error={error} />;
  if (!data) return <Loading />;
  return (
    <div className="grid gap-5">
      <section className="panel overflow-auto">
        <div className="panel-title">
          <h2>Team workload</h2>
        </div>
        <table>
          <thead>
            <tr>
              <th>Assignee</th>
              <th>Active</th>
              <th>Overdue</th>
              <th>Completed</th>
            </tr>
          </thead>
          <tbody>
            {data.workload.map((l, i) => (
              <tr key={i}>
                <td>{l.name}</td>
                <td>{l.active}</td>
                <td>{l.overdue}</td>
                <td>{l.resolved}</td>
              </tr>
            ))}
          </tbody>
        </table>
        {!data.workload.length && <Empty>No workload yet.</Empty>}
      </section>
      {(["priorities", "categories"] as const).map((key) => (
        <section className="panel overflow-auto" key={key}>
          <div className="panel-title">
            <h2>SLA by {key === "priorities" ? "priority" : "category"}</h2>
          </div>
          <table>
            <thead>
              <tr>
                <th>Group</th>
                <th>Total</th>
                <th>Overdue</th>
                <th>Completed</th>
                <th>Met SLA</th>
                <th>Compliance</th>
              </tr>
            </thead>
            <tbody>
              {data[key].map((l) => (
                <tr key={l.label}>
                  <td>{label(l.label)}</td>
                  <td>{l.total}</td>
                  <td>{l.overdue}</td>
                  <td>{l.completed}</td>
                  <td>{l.met}</td>
                  <td>{percent(l.met, l.completed)}</td>
                </tr>
              ))}
            </tbody>
          </table>
          {!data[key].length && <Empty>No tickets yet.</Empty>}
        </section>
      ))}
    </div>
  );
}
export default function Insights({
  reports,
  user,
}: {
  reports: boolean;
  user: Person;
}) {
  const { data, error } = useData<Dashboard>("/dashboard");
  if (error) return <ErrorBox error={error} />;
  if (!data) return <Loading />;
  const c = data.counts,
    done = c.resolved + c.closed,
    total = c.open + c.progress + done;
  const slices = [
    { name: "Open", value: c.open, fill: "#7863cf" },
    { name: "In progress", value: c.progress, fill: "#e3a44a" },
    { name: "Resolved", value: c.resolved, fill: "#159b89" },
    { name: "Closed", value: c.closed, fill: "#aeb1c7" },
  ];
  const stats = [
    ["Open tickets", c.open, Ticket, "bg-violet-50 text-violet-700"],
    ["In progress", c.progress, TimerReset, "bg-amber-50 text-amber-700"],
    ["Overdue", c.overdue, Clock3, "bg-rose-50 text-rose-700"],
    [
      reports ? "SLA compliance" : "Completed",
      reports ? percent(c.met, done) : done,
      CheckCircle2,
      "bg-teal-50 text-teal-700",
    ],
  ] as const;
  return (
    <>
      <PageTitle
        title={reports ? "Reports" : "Dashboard"}
        desc={
          reports
            ? "All-time workload and resolution performance. Compliance includes completed tickets only."
            : user.role === "EMPLOYEE"
              ? "An overview of your support requests."
              : "An overview of your service desk."
        }
      >
        {reports ? (
          <Button asChild>
            <a href="/api/reports/export">
              <Download />
              Export CSV
            </a>
          </Button>
        ) : (
          <span className="text-sm text-slate-500">
            {new Date().toLocaleDateString("en-US", {
              weekday: "long",
              month: "long",
              day: "numeric",
              year: "numeric",
            })}
          </span>
        )}
      </PageTitle>
      <div className="grid grid-cols-2 xl:grid-cols-4 gap-3 sm:gap-5 mb-5">
        {stats.map(([title, value, Icon, style], index) => (
          <section
            className={"panel stat-card" + (index === 0 ? " featured" : "")}
            key={title}
          >
            <div className="flex items-center justify-between gap-2">
              <div className="stat-label">{title}</div>
              <div className={"stat-icon " + (index === 0 ? "" : style)}>
                <Icon size={19} />
              </div>
            </div>
            <div className="stat-value">{value}</div>
          </section>
        ))}
      </div>
      {reports ? (
        <ReportTables />
      ) : (
        <>
          <div className="grid lg:grid-cols-[minmax(0,1.55fr)_minmax(0,1fr)] gap-5 mb-5">
            <section className="panel p-5 min-w-0">
              <div className="flex flex-wrap gap-2 justify-between items-center">
                <h2>Ticket activity</h2>
                <span className="text-slate-500 text-xs">
                  Last 14 days · UTC
                </span>
              </div>
              <div className="flex gap-4 text-xs text-slate-500 my-4">
                <span>
                  <i style={{ background: "#7863cf" }} />
                  Created
                </span>
                <span>
                  <i style={{ background: "#159b89" }} />
                  Resolved
                </span>
              </div>
              <div className="h-[250px]">
                <ResponsiveContainer width="100%" height="100%">
                  <AreaChart
                    data={data.trend}
                    margin={{ left: -24, top: 8, right: 12 }}
                  >
                    <defs>
                      {["#7863cf", "#159b89"].map((color, i) => (
                        <linearGradient
                          key={color}
                          id={"shade" + i}
                          x1="0"
                          y1="0"
                          x2="0"
                          y2="1"
                        >
                          <stop
                            offset="0%"
                            stopColor={color}
                            stopOpacity=".22"
                          />
                          <stop
                            offset="100%"
                            stopColor={color}
                            stopOpacity="0"
                          />
                        </linearGradient>
                      ))}
                    </defs>
                    <CartesianGrid
                      vertical={false}
                      strokeDasharray="4 4"
                      stroke="#eeebf4"
                    />
                    <XAxis
                      dataKey="date"
                      tickFormatter={(s) => s.slice(5).replace("-", "/")}
                      minTickGap={20}
                      tickMargin={10}
                      axisLine={false}
                      tickLine={false}
                      fontSize={11}
                    />
                    <YAxis
                      allowDecimals={false}
                      axisLine={false}
                      tickLine={false}
                      fontSize={11}
                    />
                    <Tooltip />
                    {["created", "resolved"].map((key, i) => (
                      <Area
                        key={key}
                        type="monotone"
                        isAnimationActive={false}
                        strokeWidth={2.5}
                        dataKey={key}
                        stroke={i ? "#159b89" : "#7863cf"}
                        fill={"url(#shade" + i + ")"}
                      />
                    ))}
                  </AreaChart>
                </ResponsiveContainer>
              </div>
            </section>
            <section className="panel p-5">
              <h2>Ticket status</h2>
              {total ? (
                <div className="flex flex-wrap justify-evenly gap-3 items-center mt-6 min-h-52">
                  <div className="relative">
                    <PieChart width={166} height={166}>
                      <Pie
                        data={slices}
                        dataKey="value"
                        isAnimationActive={false}
                        innerRadius={60}
                        outerRadius={81}
                        paddingAngle={2}
                        startAngle={90}
                        endAngle={-270}
                      />
                    </PieChart>
                    <div className="absolute inset-0 grid place-content-center text-center">
                      <b className="text-3xl">{total}</b>
                      <span className="text-slate-500 text-xs">
                        Total tickets
                      </span>
                    </div>
                  </div>
                  <div className="space-y-4 text-[13px] min-w-32">
                    {slices.map((s) => (
                      <div key={s.name} className="flex justify-between gap-4">
                        <span>
                          <i style={{ background: s.fill }} />
                          {s.name}
                        </span>
                        <b>{s.value}</b>
                      </div>
                    ))}
                  </div>
                </div>
              ) : (
                <Empty>No tickets yet.</Empty>
              )}
            </section>
          </div>
          <TicketList staff={user.role !== "EMPLOYEE"} compact />
        </>
      )}
    </>
  );
}
