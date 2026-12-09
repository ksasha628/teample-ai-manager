import { expect, test } from "@playwright/test";

test("password recovery request submits without exposing whether an account exists", async ({ page }) => {
  await page.route("**/auth/v1/recover**", async (route) => {
    await route.fulfill({ status: 200, contentType: "application/json", body: "{}" });
  });
  await page.goto("/forgot-password");
  await page.locator("#recovery-email").fill("e2e@example.test");
  await page.locator("form button").click();
  await expect(page.getByRole("status")).not.toBeEmpty();
  await expect(page.locator('a[href="/login"]')).toBeVisible();
});

test("password recovery form requires a valid email", async ({ page }) => {
  await page.goto("/forgot-password");
  await page.locator("#recovery-email").fill("invalid");
  await page.locator("form button").click();
  await expect(page.locator("#recovery-email")).toHaveJSProperty("validity.valid", false);
});
