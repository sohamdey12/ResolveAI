import { test, expect } from "@playwright/test";
const base = "http://localhost:18087";
test.use({ channel: process.env.BROWSER_CHANNEL || "chromium", baseURL: base });
for (const [login, role] of [
  ["admin", "Administrator"],
  ["engineer", "Support engineer"],
  ["employee", "Employee"],
]) {
  test(role + " workspace", async ({ page }) => {
    const errors: string[] = [];
    page.on("pageerror", (e) => errors.push(e.message));
    await page.setViewportSize({ width: 1440, height: 960 });
    await page.goto("/");
    await page
      .getByLabel("Work email")
      .fill(
        login === "admin"
          ? process.env.ADMIN_EMAIL!
          : login + "@resolve.example",
      );
    await page
      .getByLabel("Password")
      .fill(
        login === "admin"
          ? process.env.ADMIN_PASSWORD!
          : process.env.DEMO_PASSWORD!,
      );
    await page.getByRole("button", { name: "Sign in" }).click();
    await expect(page.getByText("Recent tickets")).toBeVisible();
    await expect(page.getByText(role, { exact: true })).toBeVisible();
    if (login === "employee" && process.env.DEMO_SCREENSHOTS === "true") {
      await expect(page.locator("tbody tr").first()).toBeVisible();
      await page.screenshot({
        path: "../.work/desk.png",
        animations: "disabled",
      });
      await page.getByRole("link", { name: "AI assistant" }).click();
      await expect(page.getByLabel("Your question")).toBeVisible();
      await page.screenshot({
        path: "../.work/assistant.png",
        animations: "disabled",
      });
      await page.getByRole("link", { name: "Dashboard" }).click();
    }
    await expect(page.getByRole("link", { name: "Users" })).toHaveCount(
      login === "admin" ? 1 : 0,
    );
    await expect(page.getByRole("link", { name: "Reports" })).toHaveCount(
      login === "employee" ? 0 : 1,
    );
    if (login === "admin") {
      await expect(page.locator("tbody tr").first()).toBeVisible();
      await expect(page.locator(".recharts-pie-sector path")).toHaveCount(4);
      await page.screenshot({ path: "../.work/dashboard.png" });
      for (const name of [
        "Reports",
        "Users",
        "SLA policies",
        "Audit log",
        "Knowledge base",
      ]) {
        await page.getByRole("link", { name, exact: true }).click();
        await expect(
          page.getByRole("heading", { name, exact: true }),
        ).toBeVisible();
        await expect(page.getByRole("alert")).toHaveCount(0);
      }
    }
    await page.locator('nav a[href="#tickets"]').click();
    await expect(page.locator("tbody a").first()).toBeVisible();
    await page.locator("tbody a").first().click();
    await expect(page.getByText("Ticket details")).toBeVisible();
    await page.getByRole("button", { name: "New ticket" }).click();
    await expect(page.getByLabel("Subject")).toBeVisible();
    await page.setViewportSize({ width: 390, height: 844 });
    await expect(page.getByLabel("Subject")).toBeVisible();
    expect(
      await page.evaluate(() => document.documentElement.scrollWidth),
    ).toBeLessThanOrEqual(390);
    await page.getByRole("button", { name: "Menu" }).click();
    await page.getByRole("link", { name: "Dashboard" }).click();
    await expect(page.getByText("Recent tickets")).toBeVisible();
    expect(
      await page.evaluate(() => document.documentElement.scrollWidth),
    ).toBeLessThanOrEqual(390);
    await page.getByRole("button", { name: "Menu" }).click();
    await page.getByRole("button", { name: "Sign out" }).click();
    await expect(page.getByText("Welcome back")).toBeVisible();
    expect(errors).toEqual([]);
  });
}
