import { expect, type Page } from "@playwright/test"

export const LEA = "lea.martin@nova.example"
export const HUGO = "hugo.bernard@nova.example"

export async function signIn(page: Page, email: string) {
  await page.goto("/login")
  await page.getByLabel("Adresse e-mail").fill(email)
  await page.getByLabel("Mot de passe", { exact: true }).fill("Demo2026!")
  await page.getByRole("button", { name: "Se connecter", exact: true }).click()
  await expect(page).toHaveURL(/\/dashboard$/)
}
