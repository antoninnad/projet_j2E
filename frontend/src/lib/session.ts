import { MVC_ROUTES, resolveAppPath } from "@/app/routes"
import { fetchWithUpload, type Fetcher } from "@/lib/upload-request"

export interface SessionAwareFetcherOptions {
  /** URL de redirection en cas de session expirée (par défaut : /login?expired=true). */
  loginUrl?: string
  baseUrl?: string
  fetcher?: Fetcher
  /** Vérifie /api/auth/session lors d'un 403 afin de détecter une session expirée ou un compte désactivé. */
  probeSessionOnForbidden?: boolean
  /** Injecté par les tests ; par défaut, change la page courante. */
  navigate?: (url: string) => void
}

/** Ces routes renvoient 401 pour des identifiants invalides, pas pour une session expirée. */
const AUTH_ENDPOINTS = ["/api/auth/login", "/api/auth/register"]

let loggingOut = false
let logoutListenersInstalled = false

function ensureLogoutListeners(): void {
  if (logoutListenersInstalled || typeof window === "undefined" || typeof document === "undefined") {
    return
  }
  logoutListenersInstalled = true
  window.addEventListener("beforeunload", () => {
    loggingOut = true
  })
  document.addEventListener(
    "submit",
    (event) => {
      if (event.target instanceof HTMLFormElement && event.target.action.includes("/logout")) {
        loggingOut = true
      }
    },
    true,
  )
}

export function isLoggingOut(): boolean {
  ensureLogoutListeners()
  return loggingOut
}

export function expiredLoginUrl(baseUrl = "/"): string {
  return `${resolveAppPath(baseUrl, MVC_ROUTES.login)}?expired=true`
}

/**
 * Enveloppe le fetch du client API : une réponse 401 (ou un 403 confirmé par /api/auth/session)
 * renvoie l'utilisateur vers la page de connexion Thymeleaf avec le message d'expiration.
 */
export function createSessionAwareFetcher({
  loginUrl,
  baseUrl = "/",
  fetcher = fetchWithUpload,
  probeSessionOnForbidden = false,
  navigate = (url) => window.location.assign(url),
}: SessionAwareFetcherOptions = {}): Fetcher {
  const target = loginUrl || expiredLoginUrl(baseUrl)
  const sessionProbeUrl = resolveAppPath(baseUrl, "/api/auth/session")
  let redirected = false
  ensureLogoutListeners()

  return async (url, init, onProgress) => {
    const response = onProgress ? await fetcher(url, init, onProgress) : await fetcher(url, init)
    const path = url.split("?")[0]
    const isAuthEndpoint = AUTH_ENDPOINTS.some((endpoint) => path.endsWith(endpoint))
    if (response.status === 401 && !isAuthEndpoint && !redirected && !isLoggingOut()) {
      redirected = true
      navigate(target)
      return response
    }
    if (response.status === 403 && probeSessionOnForbidden && !isAuthEndpoint && !redirected && !isLoggingOut()) {
      if (path.endsWith("/api/auth/session")) {
        redirected = true
        navigate(target)
      } else {
        const probe = await fetcher(sessionProbeUrl, { method: "GET", credentials: "same-origin" }).catch(
          () => null,
        )
        if (probe && (probe.status === 401 || probe.status === 403) && !redirected && !isLoggingOut()) {
          redirected = true
          navigate(target)
        }
      }
    }
    return response
  }
}
