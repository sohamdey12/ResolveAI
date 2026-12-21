import { QueryClient, useMutation, useQuery } from "@tanstack/react-query";
export type Role = "ADMIN" | "ENGINEER" | "EMPLOYEE";
export type Person = {
  id: number;
  name: string;
  role: Role;
  active: boolean;
  email: string;
  version: number;
};
export const categories = [
  "HARDWARE",
  "SOFTWARE",
  "NETWORK",
  "ACCESS",
  "OTHER",
] as const;
export const priorities = ["CRITICAL", "HIGH", "MEDIUM", "LOW"] as const;
export const states = ["OPEN", "IN_PROGRESS", "RESOLVED", "CLOSED"] as const;
export type Ticket = {
  id: number;
  title: string;
  description: string;
  category: string;
  priority: string;
  status: string;
  owner: string;
  ownerId: number;
  assigneeId: number | null;
  assignee: string | null;
  createdAt: string;
  updatedAt: string;
  dueAt: string;
  resolvedAt: string | null;
  overdue: boolean;
  version: number;
};
export type Results = { items: Ticket[]; total: number };
export type Article = {
  id: number;
  title: string;
  body: string;
  state: string;
  category: string;
  author: string;
  version: number;
  updatedAt: string;
};
export type Dashboard = {
  counts: {
    open: number;
    progress: number;
    resolved: number;
    closed: number;
    overdue: number;
    met: number;
  };
  trend: { date: string; created: number; resolved: number }[];
};
export const cache = new QueryClient({
  defaultOptions: {
    queries: { retry: false, staleTime: 10000 },
    mutations: { retry: false },
  },
});
export async function api<T>(
  path: string,
  method = "GET",
  data?: unknown,
): Promise<T> {
  const headers = new Headers();
  if (method !== "GET") {
    const csrf = await api<{ token: string }>("/csrf");
    headers.set("X-CSRF-TOKEN", csrf.token);
    if (!(data instanceof URLSearchParams))
      headers.set("Content-Type", "application/json");
  }
  const res = await fetch("/api" + path, {
    method,
    headers,
    body: data instanceof URLSearchParams ? data : JSON.stringify(data),
  });
  const payload = await res.json().catch(() => null);
  if (res.status === 401 && path !== "/login") {
    cache.removeQueries({ predicate: (q) => q.queryKey[0] !== "/me" });
    cache.setQueryData(["/me"], null);
    if (path === "/me") return null as T;
  }
  if (!res.ok)
    throw new Error(
      payload?.message ?? "The request failed. Please try again.",
    );
  return payload;
}
export function useData<T>(path: string, enabled = true) {
  return useQuery({
    queryKey: [path],
    queryFn: () => api<T>(path),
    enabled,
    refetchInterval: 60000,
  });
}
export function useSave<T = unknown>(done?: (value: T) => void) {
  return useMutation({
    mutationFn: ({
      path,
      data,
      method,
    }: {
      path: string;
      data?: unknown;
      method?: string;
    }) => api<T>(path, method ?? "POST", data),
    onSuccess: (value) => {
      void cache.invalidateQueries();
      done?.(value);
    },
  });
}
export const label = (s: string) =>
  s === "ADMIN"
    ? "Administrator"
    : s === "ENGINEER"
      ? "Support engineer"
      : s
          .toLowerCase()
          .replaceAll("_", " ")
          .replace(/^./, (v) => v.toUpperCase());
export const initials = (s: string) =>
  s
    .split(/\s+/)
    .slice(0, 2)
    .map((v) => v[0])
    .join("")
    .toUpperCase();
export const date = (s: string) =>
  new Date(s).toLocaleString("en-US", {
    month: "short",
    day: "numeric",
    hour: "numeric",
    minute: "2-digit",
  });
export const go = (path: string) => {
  location.hash = path;
};
export const percent = (n: number, total: number) =>
  total ? Math.round((n / total) * 100) + "%" : "—";
export const formData = (form: HTMLFormElement) =>
  Object.fromEntries(new FormData(form)) as Record<string, string>;
