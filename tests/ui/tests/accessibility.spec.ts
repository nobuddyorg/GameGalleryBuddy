import AxeBuilder from "@axe-core/playwright";
import { expect, type Page, test } from "@playwright/test";

// WCAG 2.2 AA, plus two rules of axe's own that Lighthouse scores.
const WCAG_TAGS = ["wcag2a", "wcag2aa", "wcag21a", "wcag21aa", "wcag22aa"];

async function expectNoViolations(page: Page) {
  const { violations } = await new AxeBuilder({ page })
    .options({
      rules: {
        "heading-order": { enabled: true },
        "landmark-one-main": { enabled: true },
      },
    })
    .withTags(WCAG_TAGS)
    .analyze();
  expect(
    violations.map(
      ({ id, help, nodes }) =>
        `${id}: ${help} (${nodes.map((node) => node.target.join(" ")).join(", ")})`,
    ),
  ).toEqual([]);
}

test("the start page", async ({ page }) => {
  await page.goto("/");
  await expectNoViolations(page);
});

test("a wallpaper, and its settings", async ({ page }) => {
  await page.goto("/");
  await page.getByLabel("BGG Username(s)").fill("alice");
  await page.getByRole("button", { name: "Generate Wallpaper" }).click();
  await expect(page.locator(".tile")).toHaveCount(40);
  await expectNoViolations(page);
  await page.getByRole("button", { name: "Settings" }).click();
  await expect(page.getByRole("button", { name: "Apply" })).toBeVisible();
  await expectNoViolations(page);
});

test("a group wallpaper with names, without links", async ({ page }) => {
  await page.goto("/collection?username=alice,bob&showName=true&showUrl=false");
  await expect(page.locator(".legend")).toBeVisible();
  await expectNoViolations(page);
});
