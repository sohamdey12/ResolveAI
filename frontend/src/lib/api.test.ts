import { afterEach, describe, it, expect, vi } from "vitest";
import { api, cache, initials, label, percent } from "./api";

describe("authenticated requests", () => {
  afterEach(() => {
    vi.unstubAllGlobals();
    cache.clear();
  });
  it("sends CSRF protection and surfaces quota errors without retrying", async () => {
    const request = vi
      .fn()
      .mockResolvedValueOnce(Response.json({ token: "test-token" }))
      .mockResolvedValueOnce(
        Response.json({ message: "AI quota reached." }, { status: 429 }),
      );
    vi.stubGlobal("fetch", request);
    await expect(
      api("/ai/search", "POST", { question: "VPN", demo: true }),
    ).rejects.toThrow("AI quota reached.");
    expect(request).toHaveBeenCalledTimes(2);
    expect(request.mock.calls[0][0]).toBe("/api/csrf");
    expect(request.mock.calls[1][1].headers.get("X-CSRF-TOKEN")).toBe(
      "test-token",
    );
  });
  it("removes cached conversations after session expiry", async () => {
    cache.setQueryData(["/ai/history"], ["Northstar VPN"]);
    vi.stubGlobal(
      "fetch",
      vi.fn().mockResolvedValue(new Response(null, { status: 401 })),
    );
    await expect(api("/me")).resolves.toBeNull();
    expect(cache.getQueryData(["/ai/history"])).toBeUndefined();
  });
});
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
