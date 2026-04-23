import { LogOut } from 'lucide-react'
import { toast } from 'sonner'
import { Avatar, AvatarFallback, AvatarImage } from '@/components/ui/avatar'
import { Button } from '@/components/ui/button'
import { ThemeToggle } from '@/components/theme-toggle'
import { useLogout } from '@/hooks/use-logout'
import type { User } from '@/api/client'

function initials(name: string): string {
  return name
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((p) => p[0]?.toUpperCase() ?? '')
    .join('')
}

export function Header({ user }: { user: User }) {
  const logout = useLogout()

  return (
    <header className="flex items-center justify-between border-b px-6 py-3">
      <div className="flex items-center gap-3">
        <Avatar className="size-8">
          <AvatarImage src={user.picture} alt="" />
          <AvatarFallback>{initials(user.name) || '?'}</AvatarFallback>
        </Avatar>
        <div className="text-sm">
          <div className="font-medium leading-tight">{user.name}</div>
          <div className="text-muted-foreground text-xs leading-tight">
            {user.email}
          </div>
        </div>
      </div>
      <div className="flex items-center gap-1">
        <ThemeToggle />
        <Button
          variant="ghost"
          size="icon"
          aria-label="Sign out"
          title="Sign out"
          disabled={logout.isPending}
          onClick={() =>
            logout.mutate(undefined, {
              onError: (err) => toast.error(`Sign-out failed: ${err.message}`),
            })
          }
        >
          <LogOut className="size-4" />
        </Button>
      </div>
    </header>
  )
}
