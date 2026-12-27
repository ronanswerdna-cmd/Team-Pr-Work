import { Analytics } from '@vercel/analytics/next'
import type { Metadata, Viewport } from 'next'
import { Inter, Space_Grotesk } from 'next/font/google'
import { BRIDGE_BOOTSTRAP_SCRIPT } from '@/lib/pr-work/bridge'
import './globals.css'

const inter = Inter({
  subsets: ['latin'],
  variable: '--font-inter',
  display: 'swap',
})

const spaceGrotesk = Space_Grotesk({
  subsets: ['latin'],
  variable: '--font-space-grotesk',
  display: 'swap',
})

export const metadata: Metadata = {
  title: 'PR WORK AUTOMATION — PR TEAM',
  description:
    "Pilotez l'automatisation de vos tâches PR.SOCIAL et Instagram : connexion des comptes, compteur de tâches et journal d'activité en direct, avec un rythme sécurisé de 30 à 55 secondes par tâche.",
  applicationName: 'PR WORK AUTOMATION',
  generator: 'v0.app',
  appleWebApp: {
    capable: true,
    title: 'PR WORK',
    statusBarStyle: 'black-translucent',
  },
}

export const viewport: Viewport = {
  colorScheme: 'dark',
  themeColor: '#121316',
  width: 'device-width',
  initialScale: 1,
  viewportFit: 'cover',
}

export default function RootLayout({
  children,
}: Readonly<{
  children: React.ReactNode
}>) {
  return (
    <html lang="fr" className={`dark ${inter.variable} ${spaceGrotesk.variable} bg-backdrop`}>
      <head>
        <script dangerouslySetInnerHTML={{ __html: BRIDGE_BOOTSTRAP_SCRIPT }} />
      </head>
      <body className="bg-backdrop font-sans text-foreground antialiased">
        {children}
        {process.env.NODE_ENV === 'production' && process.env.NEXT_PUBLIC_STATIC_EXPORT !== '1' && (
          <Analytics />
        )}
      </body>
    </html>
  )
}
