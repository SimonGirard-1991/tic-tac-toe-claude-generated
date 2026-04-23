import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card'
import type { Score } from '@/api/client'

type Props = {
  score: Score
}

function ScoreCell({ label, value }: { label: string; value: number }) {
  return (
    <div className="flex flex-col items-center gap-1">
      <div className="text-3xl font-semibold tabular-nums">{value}</div>
      <div className="text-muted-foreground text-xs uppercase tracking-wide">
        {label}
      </div>
    </div>
  )
}

export function ScoreCard({ score }: Props) {
  return (
    <Card>
      <CardHeader>
        <CardTitle className="text-sm font-medium">Your score</CardTitle>
      </CardHeader>
      <CardContent>
        <div className="grid grid-cols-3 gap-4">
          <ScoreCell label="Wins" value={score.wins} />
          <ScoreCell label="Losses" value={score.losses} />
          <ScoreCell label="Draws" value={score.draws} />
        </div>
      </CardContent>
    </Card>
  )
}
