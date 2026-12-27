/**
 * Callbacks Android → web app. Only the Android layer invokes them, and the
 * web app never advances the counter or the journal on its own.
 */
export const BRIDGE_METHODS = [
  'setPrConnected',
  'setIgConnected',
  'updateTaskCount',
  'updateBotLog',
  'updateBotStatus',
] as const

export type BridgeMethodName = (typeof BRIDGE_METHODS)[number]

export type PendingBridgeCall = [BridgeMethodName, unknown[]]

/** Native interface exposed by the Android WebView wrapper (the APK). */
export interface AndroidBridge {
  /**
   * Opens the APK's integrated browser on the login page for `site`
   * ("pr" → pr.social/login, "ig" → instagram.com/accounts/login).
   */
  openLogin?: (site: 'pr' | 'ig' | string) => void
  /**
   * Starts or stops the bot. When starting, the APK opens its integrated
   * browser on pr.social/tasks and selects the first Instagram task.
   */
  toggleBot?: (running: boolean) => void
  /**
   * Opens the APK's integrated browser for free browsing (Google by default).
   * `url` can be a full address, a domain, or a search query.
   */
  openBrowser?: (url?: string) => void
}

export interface PrWorkBridge {
  setPrConnected: (connected: boolean) => void
  setIgConnected: (connected: boolean) => void
  updateTaskCount: (count: number) => void
  updateBotLog: (message: string) => void
  updateBotStatus: (status: string) => void
}

/**
 * Runs in <head> before hydration so calls coming from Android land in a queue
 * instead of being lost while React is still mounting.
 */
export const BRIDGE_BOOTSTRAP_SCRIPT = `(function(){var methods=${JSON.stringify(
  BRIDGE_METHODS,
)};var queue=window.__prWorkQueue=window.__prWorkQueue||[];for(var i=0;i<methods.length;i++){(function(name){window[name]=function(){var args=Array.prototype.slice.call(arguments);var bridge=window.__prWorkBridge;if(bridge&&typeof bridge[name]===\"function\"){return bridge[name].apply(null,args)}queue.push([name,args])};})(methods[i])}})();`

declare global {
  interface Window {
    AndroidBridge?: AndroidBridge
    __prWorkBridge?: PrWorkBridge
    __prWorkQueue?: PendingBridgeCall[]
    setPrConnected?: (connected: boolean) => void
    setIgConnected?: (connected: boolean) => void
    updateTaskCount?: (count: number) => void
    updateBotLog?: (message: string) => void
    updateBotStatus?: (status: string) => void
  }
}
