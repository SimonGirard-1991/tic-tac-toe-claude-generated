import { Monitor, Moon, Sun } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { useTheme } from '@/providers/use-theme'

/**
 * Cycles light → dark → system. One control is simpler than a tri-state
 * dropdown and keyboard-accessible out of the box (native <button>).
 */
export function ThemeToggle() {
  const { theme, setTheme } = useTheme()

  const next = theme === 'light' ? 'dark' : theme === 'dark' ? 'system' : 'light'
  const label = `Switch theme (current: ${theme}, next: ${next})`

  const Icon = theme === 'light' ? Sun : theme === 'dark' ? Moon : Monitor

  return (
    <Button
      variant="ghost"
      size="icon"
      onClick={() => setTheme(next)}
      aria-label={label}
      title={label}
    >
      <Icon className="size-4" />
    </Button>
  )
}
