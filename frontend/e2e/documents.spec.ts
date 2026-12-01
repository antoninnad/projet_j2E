import { randomUUID } from "node:crypto"
import { expect, test, type Page } from "@playwright/test"
import { HUGO, LEA, signIn } from "./session"

const details = (page: Page) => page.getByRole("region", { name: "Détails du document" })
const finance = (page: Page) => page.getByRole("button", { name: "Ouvrir le dossier Finance", exact: true })
const favorites = (page: Page) => page.getByRole("button", { name: "Afficher les favoris" })
const preview = (page: Page) => details(page).getByLabel("Contenu du fichier")
const thresholdLabel = "Modifier le niveau d'accès"
const contributorLabel = "Ajouter un contributeur"

async function uploadText(page: Page, filename: string, content: string) {
  await finance(page).click()
  const upload = page.waitForEvent("filechooser")
  await page.getByRole("button", { name: "Importer un fichier" }).click()
  await (await upload).setFiles({ name: filename, mimeType: "text/plain", buffer: Buffer.from(content) })
  await expect(page.getByText("Fichier importé", { exact: true })).toBeVisible()
}

async function searchFile(page: Page, filename: string) {
  await page.getByRole("textbox", { name: "Rechercher dans les documents" }).fill(filename)
  await page.getByRole("button", { name: `Ouvrir le fichier ${filename} (Finance)`, exact: true }).click()
}

test("importe un fichier, le retrouve et gère son favori après rechargement", async ({ page }) => {
  const filename = `recette-${randomUUID()}.txt`
  const content = "Document importé par la recette."
  await signIn(page, LEA)
  await uploadText(page, filename, content)
  await searchFile(page, filename)
  const result = page.getByRole("button", { name: `Ouvrir le fichier ${filename} (Finance)`, exact: true })
  await expect(preview(page)).toHaveText(content)
  await details(page).getByRole("button", { name: "Ajouter aux favoris" }).click()
  await expect(details(page).getByRole("button", { name: "Retirer des favoris" })).toHaveAttribute("aria-pressed", "true")

  await page.reload()
  await favorites(page).click()
  await result.click()
  await expect(preview(page)).toHaveText(content)
  await details(page).getByRole("button", { name: "Retirer des favoris" }).click()
  await expect(result).toHaveCount(0)
  await expect(details(page).getByRole("button", { name: "Ajouter aux favoris" })).toBeVisible()

  await page.reload()
  await favorites(page).click()
  await expect(page.getByRole("button", { name: /Ouvrir le fichier budget-previsionnel\.csv/ })).toBeVisible()
  await expect(result).toHaveCount(0)
})

test("préserve le brouillon lorsque deux onglets enregistrent la même version", async ({ page, context }) => {
  const filename = "lisez-moi.txt"
  const attempt = randomUUID()
  const serverText = `Version enregistrée dans le premier onglet. ${attempt}`
  const draftText = `Brouillon conservé dans le second onglet. ${attempt}`
  const second = await context.newPage()
  const editor = (tab: Page) => tab.getByRole("textbox", { name: `Brouillon de ${filename}` })
  const save = (tab: Page) => tab.getByRole("button", { name: "Enregistrer", exact: true })

  await signIn(page, LEA)
  await second.goto("/dashboard")
  for (const tab of [page, second]) {
    await finance(tab).click()
    await tab.getByRole("button", { name: `Ouvrir le fichier ${filename}`, exact: true }).click()
    await tab.getByRole("button", { name: "Modifier le texte" }).click()
  }
  await editor(page).fill(serverText)
  await editor(second).fill(draftText)
  await save(page).click()
  await expect(preview(page)).toHaveText(serverText)

  const conflict = second.waitForResponse(response =>
    response.request().method() === "PUT" && /\/api\/files\/\d+\/content$/.test(response.url()))
  await save(second).click()
  expect((await conflict).status()).toBe(409)
  await expect(editor(second)).toHaveValue(draftText)

  await second.getByRole("button", { name: "Recharger la version récente" }).click()
  await expect(second.getByLabel("Dernière version du serveur")).toHaveText(serverText)
  await expect(editor(second)).toHaveValue(draftText)
  await expect(save(second)).toBeDisabled()
  await second.getByRole("button", { name: "Reprendre avec cette version" }).click()
  await save(second).click()
  await expect(preview(second)).toHaveText(draftText)

  await page.reload()
  await finance(page).click()
  await page.getByRole("button", { name: `Ouvrir le fichier ${filename}`, exact: true }).click()
  await expect(preview(page)).toHaveText(draftText)
})

test("gère le niveau d'accès et les contributeurs selon le compte", async ({ page, browser, baseURL, ignoreHTTPSErrors }) => {
  const filename = `partage-${randomUUID()}.txt`
  const member = await browser.newPage({ baseURL, ignoreHTTPSErrors })
  try {
    await signIn(page, HUGO)
    await uploadText(page, filename, "Document de partage.")
    await searchFile(page, filename)
    await signIn(member, "ines.petit@nova.example")
    await searchFile(member, filename)
    await expect(details(member).getByRole("heading", { name: filename })).toBeVisible()
    await expect(details(member).getByRole("button", { name: thresholdLabel })).toHaveCount(0)
    await expect(details(member).getByRole("button", { name: contributorLabel })).toHaveCount(0)

    await details(page).getByRole("button", { name: contributorLabel }).click()
    const contributors = page.getByRole("dialog", { name: contributorLabel })
    await contributors.getByLabel(contributorLabel).selectOption({ label: "Inès Petit (@ines.petit)" })
    await contributors.getByRole("button", { name: "Ajouter", exact: true }).click()
    await expect(contributors.getByRole("button", { name: "Retirer le contributeur Inès Petit" })).toBeVisible()
    await contributors.getByRole("button", { name: "Fermer", exact: true }).click()

    await details(page).getByRole("button", { name: thresholdLabel }).click()
    const ownerThreshold = page.getByRole("dialog", { name: thresholdLabel })
    await ownerThreshold.getByLabel("Seuil minimum (M)").fill("1")
    await ownerThreshold.getByRole("button", { name: "Appliquer le seuil" }).click()
    await expect(ownerThreshold.getByRole("alert")).toContainText("inférieur à votre niveau d'accès")
    await ownerThreshold.getByLabel("Seuil minimum (M)").fill("2")
    await ownerThreshold.getByRole("button", { name: "Appliquer le seuil" }).click()
    await expect(ownerThreshold.getByText("Seuil actuel M = 2")).toBeVisible()
    await ownerThreshold.getByRole("button", { name: "Fermer", exact: true }).click()
    await expect(details(page).getByRole("button", { name: thresholdLabel })).toBeVisible()

    await page.setViewportSize({ width: 390, height: 844 })
    await details(page).getByRole("button", { name: contributorLabel }).click()
    await expect(contributors.getByLabel(contributorLabel)).toBeVisible()
    expect(await contributors.evaluate(dialog => dialog.scrollWidth <= dialog.clientWidth)).toBe(true)
    await contributors.getByRole("button", { name: "Fermer", exact: true }).click()

    await member.context().clearCookies()
    await signIn(member, LEA)
    await searchFile(member, filename)
    await details(member).getByRole("button", { name: thresholdLabel }).click()
    const higherLevel = member.getByRole("dialog", { name: thresholdLabel })
    await higherLevel.getByLabel("Seuil minimum (M)").fill("1")
    await higherLevel.getByRole("button", { name: "Appliquer le seuil" }).click()
    await expect(higherLevel.getByText("Seuil actuel M = 1")).toBeVisible()
    await expect(higherLevel.getByRole("button", { name: "Appliquer le seuil" })).toBeDisabled()
    await higherLevel.getByRole("button", { name: "Fermer", exact: true }).click()
    await expect(details(member).getByRole("button", { name: thresholdLabel })).toHaveCount(0)
  } finally {
    await member.close()
  }
})
