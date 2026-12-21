import { describe, it, expect } from "vitest";
import { initials, label, percent } from "./api";
describe("desk formatting", () => {
  it("recognizes the support role and workflow states", () => {
    expect(label("ENGINEER")).toBe("Support engineer");
    expect(label("IN_PROGRESS")).toBe("In progress");
  });
  it("distinguishes an empty sample from a missed SLA", () => {
    expect(percent(0, 0)).toBe("—");
    expect(percent(0, 3)).toBe("0%");
    expect(percent(2, 3)).toBe("67%");
  });
  it("extracts initials for the sidebar", () =>
    expect(initials("Maya Chen")).toBe("MC"));
});
