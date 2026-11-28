import { devices, expect, test, type Page } from "@playwright/test"
import { HUGO, signIn } from "./session"

test.use({ ...devices["Pixel 7"], viewport: { width: 390, height: 844 } })

async function expectNoHorizontalOverflow(page: Page) {
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true)
}

test("Documents et Chat restent utilisables sur un écran mobile de 320 à 390 px", async ({ page }) => {
  await signIn(page, HUGO)
  const explorer = page.getByRole("region", { name: "Explorateur de fichiers" })
  const details = page.getByRole("region", { name: "Détails du document" })
  await explorer.getByRole("button", { name: "Ouvrir le dossier Finance", exact: true }).tap()
  await explorer.getByRole("button", { name: "Ouvrir le fichier lisez-moi.txt", exact: true }).tap()
  await expect(details).toBeFocused()
  await expect(details.getByLabel("Contenu du fichier")).toBeVisible()
  const explorerBox = await explorer.boundingBox()
  const detailsBox = await details.boundingBox()
  expect(explorerBox).not.toBeNull()
  expect(detailsBox).not.toBeNull()
  expect(detailsBox!.y).toBeGreaterThanOrEqual(explorerBox!.y + explorerBox!.height)
  await expectNoHorizontalOverflow(page)
  await details.getByRole("button", { name: "Revenir à la liste" }).tap()
  await expect(explorer).toBeFocused()

  await page.setViewportSize({ width: 320, height: 640 })
  await expectNoHorizontalOverflow(page)
  const menu = page.getByRole("button", { name: "Ouvrir le menu latéral" })
  await menu.press("Enter")
  await expect(page.getByRole("dialog", { name: "Navigation Lagui" })).toBeVisible()
  await page.keyboard.press("Escape")
  await expect(menu).toBeFocused()
  await menu.tap()
  await page.getByRole("tab", { name: /^Chat privé/ }).tap()

  const conversations = page.getByRole("heading", { name: "Conversations", exact: true })
  await page.getByRole("list", { name: "Conversations" }).getByRole("button", { name: /^Léa Martin/ }).tap()
  await expect(page.getByRole("heading", { name: "Léa Martin", exact: true })).toBeFocused()
  await expect(conversations).toBeHidden()
  await expect(page.getByRole("textbox", { name: "Votre message" })).toBeVisible()
  await expectNoHorizontalOverflow(page)
  await page.getByRole("button", { name: "Retour aux conversations" }).tap()
  await expect(conversations).toBeFocused()
})
