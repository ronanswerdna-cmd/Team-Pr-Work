export const GOOGLE_HOME = 'https://www.google.com/webhp?hl=fr&gl=fr'
export const GOOGLE_SEARCH_BASE = 'https://www.google.com/search?hl=fr&q='

export function googleSearchUrl(query: string): string {
  return `${GOOGLE_SEARCH_BASE}${encodeURIComponent(query.trim())}`
}

const HOST_PATTERN = /^[a-z0-9-]+(\.[a-z0-9-]+)+([/:?#].*)?$/i
const LOCALHOST_PATTERN = /^localhost(:\d+)?([/?#].*)?$/i

/** Turns what the user typed into a URL: full address, domain, or Google search. */
export function resolveBrowserInput(raw: string): string {
  const input = raw.trim()
  if (!input) return GOOGLE_HOME
  if (/^https?:\/\//i.test(input)) return input
  if (!/\s/.test(input) && (HOST_PATTERN.test(input) || LOCALHOST_PATTERN.test(input))) {
    return `https://${input}`
  }
  return googleSearchUrl(input)
}

export function hostOf(url: string): string {
  try {
    return new URL(url).host
  } catch {
    return ''
  }
}

/** Address-bar display form: no scheme, no leading www. */
export function readableUrl(url: string): string {
  return url.replace(/^https?:\/\//i, '').replace(/^www\./i, '')
}

export function isGoogleHome(url: string | null): boolean {
  if (!url) return true
  try {
    const parsed = new URL(url)
    const host = parsed.hostname.toLowerCase().replace(/^www\./, '')
    if (!/^google\.[a-z.]+$/.test(host)) return false
    return parsed.pathname === '/' || parsed.pathname === '/webhp'
  } catch {
    return false
  }
}

export function googleQueryOf(url: string | null): string {
  if (!url) return ''
  try {
    const parsed = new URL(url)
    if (/^google\./.test(parsed.hostname.replace(/^www\./, '')) && parsed.pathname === '/search') {
      return (parsed.searchParams.get('q') ?? '').trim()
    }
  } catch {
    // Not a URL we can parse.
  }
  return ''
}

export interface QuickLink {
  id: 'google' | 'youtube' | 'instagram' | 'prsocial' | 'gmail' | 'wikipedia'
  label: string
  url: string
}

export const BROWSER_QUICK_LINKS: QuickLink[] = [
  { id: 'google', label: 'Google', url: GOOGLE_HOME },
  { id: 'youtube', label: 'YouTube', url: 'https://www.youtube.com/' },
  { id: 'instagram', label: 'Instagram', url: 'https://www.instagram.com/' },
  { id: 'prsocial', label: 'PR.Social', url: 'https://pr.social/' },
  { id: 'wikipedia', label: 'Wikipédia', url: 'https://fr.wikipedia.org/' },
  { id: 'gmail', label: 'Gmail', url: 'https://mail.google.com/' },
]

const FRAME_BLOCKED_HOSTS = [
  'google.com',
  'google.fr',
  'gmail.com',
  'instagram.com',
  'facebook.com',
  'youtube.com',
  'pr.social',
  'github.com',
  'x.com',
  'twitter.com',
  'tiktok.com',
  'linkedin.com',
  'bing.com',
  'duckduckgo.com',
]

/**
 * Hosts that send X-Frame-Options / frame-ancestors and therefore stay blank in an
 * iframe. Only relevant to the web preview: the APK renders them in a native WebView.
 */
export function blocksEmbedding(url: string): boolean {
  const host = hostOf(url).toLowerCase().replace(/^www\./, '')
  if (/^google\.[a-z.]+$/.test(host)) return true
  return FRAME_BLOCKED_HOSTS.some((blocked) => host === blocked || host.endsWith(`.${blocked}`))
}
