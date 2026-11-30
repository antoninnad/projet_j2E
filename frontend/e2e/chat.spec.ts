import { randomUUID } from "node:crypto"
import { expect, test, type Page, type WebSocketRoute } from "@playwright/test"
import { HUGO, LEA, signIn } from "./session"

const chatTab = (page: Page) => page.getByRole("tab", { name: /^Chat privé/ })
const messages = (page: Page) => page.getByRole("log", { name: "Messages" })

async function sendMessage(page: Page, content: string) {
  const response = page.waitForResponse(result =>
    result.request().method() === "POST" && /\/api\/conversations\/\d+\/messages$/.test(result.url()))
  await page.getByRole("textbox", { name: "Votre message" }).fill(content)
  await page.getByRole("button", { name: "Envoyer", exact: true }).click()
  expect((await response).status()).toBe(201)
  await expect(messages(page).getByText(content, { exact: true })).toHaveCount(1)
}

test("deux comptes reçoivent les messages, les non-lus et le rattrapage après coupure", async ({
  page, browser, baseURL, ignoreHTTPSErrors,
}) => {
  const recipient = await browser.newContext({ baseURL, ignoreHTTPSErrors })
  try {
    const hugo = await recipient.newPage()
    let socket: WebSocketRoute | undefined
    let online = true
    await hugo.routeWebSocket("**/ws/chat", route => {
      if (!online) return route.close({ code: 1012 })
      socket = route
      route.connectToServer()
    })

    await Promise.all([signIn(page, LEA), signIn(hugo, HUGO)])
    await expect.poll(() => socket !== undefined).toBe(true)
    const unread = await hugo.request.get("/api/conversations/unread")
    expect(unread.ok()).toBe(true)
    const { total } = await unread.json() as { total: number }

    await page.getByRole("tab", { name: "Annuaire" }).click()
    await page.getByRole("button", { name: "Envoyer un message à Hugo Bernard" }).click()
    await expect(page.getByRole("heading", { name: "Hugo Bernard" })).toBeVisible()

    const attempt = randomUUID()
    const first = `Bonjour Hugo. ${attempt}`
    const reply = `Bonjour Léa. ${attempt}`
    const missed = `Message envoyé pendant la coupure. ${attempt}`
    await sendMessage(page, first)
    await expect(chatTab(hugo)).toHaveAccessibleName(`Chat privé, ${total + 1} non lus`)

    await chatTab(hugo).click()
    await hugo.getByRole("list", { name: "Conversations" }).getByRole("button", { name: /^Léa Martin/ }).click()
    await expect(messages(hugo).getByText(first, { exact: true })).toBeVisible()
    await expect(chatTab(hugo)).toHaveAccessibleName("Chat privé")
    await sendMessage(hugo, reply)
    await expect(messages(page).getByText(reply, { exact: true })).toBeVisible()

    online = false
    await socket?.close({ code: 1012 })
    await expect(hugo.getByText(/Reconnexion en cours/)).toBeVisible()
    await sendMessage(page, missed)
    await expect(messages(hugo).getByText(missed, { exact: true })).toHaveCount(0)
    online = true
    await expect(messages(hugo).getByText(missed, { exact: true })).toBeVisible()
    await expect(messages(hugo).getByText(reply, { exact: true })).toHaveCount(1)
    await expect(messages(hugo).getByText(missed, { exact: true })).toHaveCount(1)
  } finally {
    await recipient.close()
  }
})
