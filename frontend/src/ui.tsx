import { useState, type ReactNode } from "react";
import { Dialog } from "radix-ui";
import { Inbox, X, AlertCircle } from "lucide-react";
import { Button } from "./components/ui/button";
import { label } from "./api";
export { Button };
export function Loading() {
  return (
    <div role="status" className="grid gap-4 animate-pulse">
      <span className="sr-only">Loading</span>
      {[1, 2, 3].map((i) => (
        <div key={i} className="h-24 rounded-xl bg-slate-200" />
      ))}
    </div>
  );
}
export function ErrorBox({ error }: { error: Error | null }) {
  return (
    error && (
      <div
        role="alert"
        className="flex gap-2 items-center rounded-lg bg-red-50 text-red-800 p-3 text-sm"
      >
        <AlertCircle size={16} />
        {error.message}
      </div>
    )
  );
}
export function Empty({ children }: { children: ReactNode }) {
  return (
    <div className="p-10 grid justify-items-center gap-3 text-slate-500 text-center">
      <span className="grid place-items-center size-12 rounded-2xl bg-violet-50 text-primary">
        <Inbox size={22} />
      </span>
      {children}
    </div>
  );
}
export function Badge({ value }: { value: string }) {
  return <span className={"badge " + value}>{label(value)}</span>;
}
export function PageTitle({
  title,
  desc,
  children,
}: {
  title: string;
  desc?: string;
  children?: ReactNode;
}) {
  return (
    <div className="flex items-center justify-between gap-4 flex-wrap mb-7">
      <div>
        <h1>{title}</h1>
        {desc && <p className="mt-2 text-slate-500 leading-relaxed">{desc}</p>}
      </div>
      {children}
    </div>
  );
}
export function Options({ items }: { items: readonly string[] }) {
  return items.map((v) => (
    <option key={v} value={v}>
      {label(v)}
    </option>
  ));
}
export function Modal({
  title,
  close,
  children,
}: {
  title: string;
  close: () => void;
  children: ReactNode;
}) {
  return (
    <Dialog.Root open onOpenChange={(v) => !v && close()}>
      <Dialog.Portal>
        <Dialog.Overlay className="fixed inset-0 bg-slate-950/45 z-40" />
        <Dialog.Content
          aria-describedby={undefined}
          className="fixed z-50 bg-white p-6 rounded-2xl w-[min(92vw,540px)] max-h-[90dvh] overflow-auto top-1/2 left-1/2 -translate-1/2 shadow-xl"
        >
          <div className="flex items-center justify-between mb-5">
            <Dialog.Title>{title}</Dialog.Title>
            <Dialog.Close asChild>
              <Button size="icon" variant="ghost" aria-label="Close dialog">
                <X />
              </Button>
            </Dialog.Close>
          </div>
          {children}
        </Dialog.Content>
      </Dialog.Portal>
    </Dialog.Root>
  );
}
export function Confirm({
  title,
  action,
  children,
}: {
  title: string;
  action: () => void;
  children?: ReactNode;
}) {
  const [open, set] = useState(false);
  return (
    <>
      <Button type="button" onClick={() => set(true)}>
        {title}
      </Button>
      {open && (
        <Modal title={title} close={() => set(false)}>
          <p>{children ?? "Confirm these changes?"}</p>
          <div className="mt-5 flex justify-end gap-2">
            <Button variant="outline" onClick={() => set(false)}>
              Cancel
            </Button>
            <Button
              onClick={() => {
                set(false);
                action();
              }}
            >
              Confirm
            </Button>
          </div>
        </Modal>
      )}
    </>
  );
}
export function Pager({
  page,
  set,
  more,
}: {
  page: number;
  set: (n: number) => void;
  more: boolean;
}) {
  return (
    <div className="flex items-center justify-end gap-3 p-4 border-t text-xs">
      <Button
        size="sm"
        variant="outline"
        disabled={!page}
        onClick={() => set(page - 1)}
      >
        Previous
      </Button>
      Page {page + 1}
      <Button
        size="sm"
        variant="outline"
        disabled={!more}
        onClick={() => set(page + 1)}
      >
        Next
      </Button>
    </div>
  );
}
