import { expect, test } from "@playwright/test"
import { HUGO, LEA, signIn } from "./session"

const INES = "ines.petit@nova.example"
const NADIA = "nadia.roux@horizon.example"

test("le point d'entrée de démo sert Thymeleaf, les assets et l'API", async ({ page }) => {
  for (const [path, title] of [
    ["/", /Lagui/],
    ["/login", /Connexion.*Lagui/],
    ["/register", /Inscription.*Lagui/],
  ] as const) {
    const response = await page.goto(path)
    expect(response?.ok()).toBe(true)
    expect(response?.headers()["content-type"]).toContain("text/html")
    await expect(page).toHaveTitle(title)
  }
  await page.goto("/dashboard")
  await expect(page).toHaveURL(/\/login\?required=true$/)
  for (const [path, mediaType] of [["/ui/app.css", "text/css"], ["/ui/app.js", /javascript/]] as const) {
    const response = await page.request.get(path)
    expect(response.ok()).toBe(true)
    expect(response.headers()["content-type"]).toEqual(expect.stringMatching(mediaType))
  }
  expect((await page.request.get("/api/folders/roots")).status()).toBe(403)
})

test("les comptes de démo voient les documents autorisés et leur entreprise", async ({ page, context }) => {
  const explorer = page.getByRole("region", { name: "Explorateur de fichiers" })
  const details = page.getByRole("region", { name: "Détails du document" })
  const openFolder = (name: string) => explorer.getByRole("button", { name: `Ouvrir le dossier ${name}`, exact: true })
  const openFile = (name: string) => explorer.getByRole("button", { name: `Ouvrir le fichier ${name}`, exact: true })

  await signIn(page, INES)
  await openFolder("Finance").click()
  await expect(openFile("lisez-moi.txt")).toBeVisible()
  await expect(openFolder("Budget 2026")).toHaveCount(0)
  await expect(openFolder("Confidentiel")).toHaveCount(0)
  await explorer.getByRole("textbox", { name: "Rechercher dans les documents" }).fill("budget-previsionnel.csv")
  await expect(explorer.getByText("Aucun document ne correspond à cette recherche.")).toBeVisible()

  await context.clearCookies()
  await signIn(page, HUGO)
  await openFolder("Finance").click()
  await expect(openFolder("Budget 2026")).toBeVisible()
  await expect(openFolder("Confidentiel")).toHaveCount(0)
  await openFolder("Budget 2026").click()
  await openFile("budget-previsionnel.csv").click()
  await expect(details.getByRole("button", { name: "Modifier le texte" })).toBeVisible()
  await expect(details.getByRole("button", { name: "Supprimer le fichier" })).toHaveCount(0)

  await context.clearCookies()
  await signIn(page, LEA)
  await openFolder("Finance").click()
  await openFolder("Confidentiel").click()
  const payslip = page.waitForResponse(response => /\/api\/files\/\d+\/content$/.test(response.url()))
  await openFile("salaires-2026.csv").click()
  await expect(details.getByLabel("Contenu du fichier")).toBeVisible()
  const contentUrl = (await payslip).url()
  await page.getByRole("tab", { name: "Activité" }).click()
  await expect(page.getByRole("heading", { name: "Activité récente" })).toBeVisible()

  await context.clearCookies()
  await signIn(page, NADIA)
  await expect(openFolder("Exploitation")).toBeVisible()
  await expect(openFolder("Finance")).toHaveCount(0)
  expect((await page.request.get(contentUrl)).status()).toBe(404)
})
