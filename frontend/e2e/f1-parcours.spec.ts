import { randomUUID } from "node:crypto"
import { expect, test, type Page } from "@playwright/test"
import { signIn } from "./session"

const CAMILLE = "camille.laurent@nova.example"
const NADIA = "nadia.roux@horizon.example"

async function expectNoHorizontalOverflow(page: Page) {
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true)
}

test("sert les routes Thymeleaf, les fragments communs et les assets compilés sur un point d'entrée unique (T02, T13, T45)", async ({
  page,
  request,
}) => {
  // Vérification des assets React/Tailwind servis par Spring Boot (/ui/*)
  const [cssRes, jsRes, favRes] = await Promise.all([
    request.get("/ui/app.css"),
    request.get("/ui/app.js"),
    request.get("/ui/favicon.svg"),
  ])
  expect(cssRes.status()).toBe(200)
  expect(jsRes.status()).toBe(200)
  expect(favRes.status()).toBe(200)
  expect(await cssRes.text()).toContain("active-sidebar-item")

  // GET / : page d'accueil Thymeleaf avec en-tête, lien d'évitement et pied de page communs
  await page.goto("/")
  await expect(page).toHaveTitle(/Accueil — Lagui/)
  await expect(page.getByRole("link", { name: "Aller au contenu principal" })).toHaveAttribute("href", "#contenu")
  await expect(page.getByRole("navigation", { name: "Navigation principale" })).toBeVisible()
  await expect(page.getByRole("navigation", { name: "Liens de pied de page" })).toBeVisible()

  // GET /dashboard anonyme -> redirection vers /login?required=true avec message explicite
  await page.goto("/dashboard")
  await expect(page).toHaveURL(/\/login\?required=true$/)
  await expect(page.getByRole("alert")).toContainText(
    "Veuillez vous connecter pour accéder à votre tableau de bord.",
  )

  // GET /register : formulaire complet Thymeleaf avec jeton CSRF
  await page.goto("/register")
  await expect(page).toHaveTitle(/Inscription — Lagui/)
  await expect(page.getByLabel("Prénom")).toBeVisible()
  await expect(page.getByLabel("Nom", { exact: true })).toBeVisible()
  await expect(page.getByLabel("Adresse e-mail professionnelle")).toBeVisible()
  await expect(page.getByLabel("Identifiant")).toBeVisible()
  await expect(page.getByLabel("Code entreprise")).toBeVisible()
  expect(await page.locator('form[action="/register"] input[name="_csrf"]').count()).toBeGreaterThanOrEqual(1)
})

test("permet à l'administrateur plateforme de créer une entreprise isolée et son premier administrateur (T12, T13)", async ({
  page,
  browser,
  baseURL,
}) => {
  const suffix = randomUUID().slice(0, 8)
  const code = `BOR-${suffix.toUpperCase()}`
  const adminEmail = `claire.${suffix}@boreal.example`
  const adminUsername = `claire.${suffix}`

  await page.goto("/adminLogin")
  await page.getByLabel("Identifiant administrateur").fill("admin")
  await page.getByLabel("Mot de passe", { exact: true }).fill("admin123")
  await page.getByRole("button", { name: "Se connecter" }).click()
  await expect(page).toHaveURL(/\/admin\/dashboard\/listCompanies$/)
  await expect(page.getByRole("heading", { name: "Atelier Nova" })).toBeVisible()

  await page.getByRole("link", { name: "Inscriptions & Entreprises" }).click()
  await expect(page).toHaveURL(/\/admin\/dashboard$/)

  await page.getByLabel("Nom de l'entreprise").fill(`Studio Boréal ${suffix}`)
  await page.getByLabel("Code d'entreprise").fill(code)
  await page.getByLabel("Prénom de l'administrateur").fill("Claire")
  await page.getByLabel("Nom de l'administrateur", { exact: true }).fill("Moreau")
  await page.getByLabel("Identifiant administrateur").fill(adminUsername)
  await page.getByLabel("Email administrateur").fill(adminEmail)
  await page.getByLabel("Mot de passe initial").fill("Secret123!")
  await page.getByLabel("Confirmation du mot de passe").fill("Secret123!")
  await page.getByRole("button", { name: "Créer l'entreprise" }).click()

  await expect(page.getByRole("status")).toContainText(`Studio Boréal ${suffix}`)
  await expect(page.getByRole("status")).toContainText(code)

  // Le nouvel administrateur se connecte et ne voit aucune donnée des autres entreprises
  const borealContext = await browser.newContext({ baseURL })
  try {
    const borealPage = await borealContext.newPage()
    await borealPage.goto("/login")
    await borealPage.getByLabel("Adresse e-mail").fill(adminEmail)
    await borealPage.getByLabel("Mot de passe", { exact: true }).fill("Secret123!")
    await borealPage.getByRole("button", { name: "Se connecter", exact: true }).click()
    await expect(borealPage).toHaveURL(/\/dashboard$/)
    await expect(borealPage.getByText("Aucun dossier de département accessible.")).toBeVisible()

    await borealPage.getByRole("tab", { name: "Annuaire" }).click()
    const directoryPanel = borealPage.getByRole("tabpanel", { name: "Annuaire" })
    await expect(directoryPanel.getByText("Claire Moreau")).toBeVisible()
    await expect(directoryPanel.getByText("Camille Laurent")).toHaveCount(0)
  } finally {
    await borealContext.close()
  }
})

test("parcours complet : inscription, refus avant approbation, validation et affectation React, ressources autorisées, profil, partage de dossier, activité, déconnexion et expiration (T13, T17, T28, T30, T37, T42)", async ({
  page,
  browser,
  baseURL,
}) => {
  const suffix = randomUUID().slice(0, 8)
  const email = `marc.${suffix}@nova.example`
  const username = `marc.${suffix}`

  // 1. Inscription d'un nouveau salarié dans Atelier Nova (code NOVA)
  await page.goto("/register")
  await page.getByLabel("Prénom").fill("Marc")
  await page.getByLabel("Nom", { exact: true }).fill("Leroy")
  await page.getByLabel("Adresse e-mail professionnelle").fill(email)
  await page.getByLabel("Identifiant").fill(username)
  await page.getByLabel("Code entreprise").fill("NOVA")
  await page.getByLabel("Mot de passe", { exact: true }).fill("Secret123!")
  await page.getByLabel("Confirmation").fill("Secret123!")
  await page.getByRole("button", { name: "Envoyer ma demande" }).click()

  await expect(page).toHaveURL(/\/login$/)
  await expect(page.getByRole("status")).toContainText("Votre demande d'inscription a bien été enregistrée")

  // 2. Tentative de connexion refusée tant que le compte est PENDING
  await page.getByLabel("Adresse e-mail").fill(email)
  await page.getByLabel("Mot de passe", { exact: true }).fill("Secret123!")
  await page.getByRole("button", { name: "Se connecter", exact: true }).click()
  await expect(page).toHaveURL(/\/login\?error=pending$/)
  await expect(page.getByRole("alert")).toContainText("en attente d'approbation")

  // 3. Approbation et affectation au département Finance (niveau L = 0) par l'administratrice dans React
  const adminContext = await browser.newContext({ baseURL })
  try {
    const adminPage = await adminContext.newPage()
    await signIn(adminPage, CAMILLE)
    await adminPage.getByRole("tab", { name: "Administration" }).click()

    const pendingRow = adminPage.getByRole("row", {
      name: new RegExp(`Marc Leroy.*${username}.*En attente`),
    })
    await expect(pendingRow).toBeVisible()
    await pendingRow.getByRole("button", { name: "Approuver" }).click()
    await expect(pendingRow).toHaveCount(0)
    await expect(
      adminPage.getByRole("row", { name: new RegExp(`Marc Leroy.*${username}.*Actif`) }),
    ).toBeVisible()

    // Affectation au département Finance au niveau restreint L = 3
    await adminPage.getByRole("button", { name: "Finance", exact: true }).click()
    await adminPage
      .getByLabel("Affecter un membre actif")
      .selectOption({ label: `Marc Leroy (@${username})` })
    await adminPage.locator("#assign-member-level").fill("3")
    await adminPage.getByRole("button", { name: "Affecter" }).click()
    await expect(
      adminPage
        .getByRole("region", { name: /Membres du département « Finance »/ })
        .getByText("Marc Leroy"),
    ).toBeVisible()

    // Partage d'un sous-dossier (T28) : vérification sur « Factures » dans Finance
    await adminPage.getByRole("tab", { name: "Documents" }).click()
    await adminPage.getByRole("button", { name: "Ouvrir le dossier Finance", exact: true }).click()
    await adminPage.getByRole("button", { name: "Ouvrir le dossier Factures", exact: true }).click()
    const folderDetails = adminPage.getByRole("region", { name: "Détails du document" })
    await expect(folderDetails.getByRole("button", { name: "Modifier le niveau d'accès" })).toBeVisible()
    await folderDetails.getByRole("button", { name: "Afficher l'historique" }).click()
    await expect(folderDetails.getByRole("button", { name: "Masquer l'historique" })).toBeVisible()
  } finally {
    await adminContext.close()
  }

  // 4. Connexion du salarié approuvé : synthèse Thymeleaf + explorateur filtrés selon le niveau L = 0
  await page.goto("/login")
  await page.getByLabel("Adresse e-mail").fill(email)
  await page.getByLabel("Mot de passe", { exact: true }).fill("Secret123!")
  await page.getByRole("button", { name: "Se connecter", exact: true }).click()
  await expect(page).toHaveURL(/\/dashboard$/)

  const summary = page.getByRole("region", { name: "Mes départements accessibles" })
  await expect(summary.getByText("Finance")).toBeVisible()
  await expect(summary.getByText("Ressources humaines")).toHaveCount(0)

  const explorer = page.getByRole("region", { name: "Explorateur de fichiers" })
  await explorer.getByRole("button", { name: "Ouvrir le dossier Finance", exact: true }).click()
  await expect(explorer.getByRole("button", { name: "Ouvrir le fichier lisez-moi.txt", exact: true })).toBeVisible()
  await expect(explorer.getByRole("button", { name: "Ouvrir le dossier Budget 2026", exact: true })).toHaveCount(0)
  await expect(explorer.getByRole("button", { name: "Ouvrir le dossier Confidentiel", exact: true })).toHaveCount(0)

  // 5. Édition du profil, mot de passe et consultation de l'annuaire isolé (T30)
  await page.getByRole("tab", { name: "Annuaire" }).click()
  await page.getByLabel("Prénom").fill("Marc-Antoine")
  await page.getByLabel("Biographie").fill("Analyste junior au département Finance.")
  await page.getByLabel("URL de l'avatar").fill("/ui/favicon.svg")
  await page.getByRole("button", { name: "Enregistrer mon profil" }).click()
  await expect(page.getByText("Votre profil a bien été enregistré.")).toBeVisible()

  // Isolation de l'annuaire : Nadia Roux (Horizon Logistique) est introuvable depuis Atelier Nova
  await page.getByRole("textbox", { name: "Rechercher un collègue" }).fill("Nadia")
  await expect(page.getByText("Aucun collègue trouvé")).toBeVisible()
  await page.getByRole("textbox", { name: "Rechercher un collègue" }).fill("Camille")
  await page.getByRole("button", { name: "Voir le profil" }).first().click()
  await expect(page.getByRole("dialog").getByText("@camille.laurent")).toBeVisible()
  await page.getByRole("button", { name: "Fermer la fiche profil" }).click()

  // Changement de mot de passe
  await page.getByLabel("Mot de passe actuel").fill("Secret123!")
  await page.getByLabel("Nouveau mot de passe").fill("NouveauSecret2026!")
  await page.getByLabel("Confirmation").fill("NouveauSecret2026!")
  await page.getByRole("button", { name: "Mettre à jour le mot de passe" }).click()
  await expect(page.getByText("Votre mot de passe a été modifié avec succès.")).toBeVisible()

  // 6. Déconnexion puis reconnexion avec le nouveau mot de passe
  await page
    .getByRole("navigation", { name: "Navigation principale" })
    .getByRole("button", { name: "Déconnexion" })
    .click()
  await expect(page).toHaveURL(/\/login\?logout$/)
  await expect(page.getByRole("status")).toContainText("Vous avez été déconnecté avec succès.")

  await page.getByLabel("Adresse e-mail").fill(email)
  await page.getByLabel("Mot de passe", { exact: true }).fill("NouveauSecret2026!")
  await page.getByRole("button", { name: "Se connecter", exact: true }).click()
  await expect(page).toHaveURL(/\/dashboard$/)

  // Persistance du profil vérifiée après reconnexion
  await page.getByRole("tab", { name: "Annuaire" }).click()
  await expect(page.getByLabel("Prénom")).toHaveValue("Marc-Antoine")
  await expect(page.getByLabel("Biographie")).toHaveValue("Analyste junior au département Finance.")

  // 7. Expiration de session : perte du cookie de session -> redirection vers /login?expired=true
  await page.context().clearCookies()
  await page.getByRole("tab", { name: "Activité" }).click()
  await expect(page).toHaveURL(/\/login\?expired=true$/)
  await expect(page.getByRole("alert")).toContainText("Votre session a expiré.")
})

test("les pages publiques et les écrans F1 (Annuaire, Activité, Administration) restent sans débordement sur mobile 320 à 390 px (T38, T42)", async ({
  page,
}) => {
  for (const width of [390, 320]) {
    await page.setViewportSize({ width, height: 800 })

    for (const publicRoute of ["/", "/login", "/register"]) {
      await page.goto(publicRoute)
      await expectNoHorizontalOverflow(page)
    }
  }

  await page.setViewportSize({ width: 390, height: 844 })
  await signIn(page, NADIA)

  for (const tabName of ["Annuaire", "Activité", "Administration"]) {
    await page.getByRole("button", { name: "Ouvrir le menu latéral" }).click()
    await page.getByRole("tab", { name: tabName }).click()
    await expectNoHorizontalOverflow(page)
  }

  await page.setViewportSize({ width: 320, height: 640 })
  await expectNoHorizontalOverflow(page)
})
