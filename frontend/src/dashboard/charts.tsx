import {
  Area,
  AreaChart,
  Bar,
  BarChart,
  CartesianGrid,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts'
import type { Count } from './types'

// One series everywhere, so one hue (no legend needed). Colours are CSS variables so dark mode swaps them.
const SERIES = 'var(--series-1)'
const GRID = 'var(--chart-grid)'
const AXIS = { fontSize: 12, fill: 'var(--muted)' }

function ChartTooltip({ active, payload, label, unit }: { active?: boolean; payload?: { value: number }[]; label?: string; unit: string }) {
  if (!active || !payload?.length) return null
  const value = payload[0].value
  return (
    <div className="chart-tooltip">
      <div className="muted small">{label}</div>
      <strong>
        {value} {value === 1 ? unit : `${unit}s`}
      </strong>
    </div>
  )
}

/** Reports per day: an area under a 2px line, with a crosshair tooltip. */
export function DailyTrendChart({ data }: { data: Count[] }) {
  const rows = data.map((d) => ({
    ...d,
    day: new Date(d.label + 'T00:00:00').toLocaleDateString(undefined, { month: 'short', day: 'numeric' }),
  }))
  return (
    <ResponsiveContainer width="100%" height={220}>
      <AreaChart data={rows} margin={{ top: 8, right: 8, bottom: 0, left: -16 }}>
        <CartesianGrid vertical={false} stroke={GRID} />
        <XAxis dataKey="day" tick={AXIS} tickLine={false} axisLine={false} minTickGap={24} />
        <YAxis allowDecimals={false} tick={AXIS} tickLine={false} axisLine={false} width={40} />
        <Tooltip content={<ChartTooltip unit="report" />} cursor={{ stroke: 'var(--muted)', strokeDasharray: '3 3' }} />
        <Area
          type="monotone"
          dataKey="count"
          stroke={SERIES}
          strokeWidth={2}
          fill={SERIES}
          fillOpacity={0.12}
          activeDot={{ r: 4, strokeWidth: 2, stroke: 'var(--surface)' }}
          isAnimationActive={false}
        />
      </AreaChart>
    </ResponsiveContainer>
  )
}

/** Vertical bars along a category axis (hours of the day, severities). */
export function ColumnChart({ data, height = 220, unit = 'report' }: { data: Count[]; height?: number; unit?: string }) {
  return (
    <ResponsiveContainer width="100%" height={height}>
      <BarChart data={data} margin={{ top: 8, right: 8, bottom: 0, left: -16 }} barCategoryGap="20%">
        <CartesianGrid vertical={false} stroke={GRID} />
        <XAxis dataKey="label" tick={AXIS} tickLine={false} axisLine={false} interval="preserveStartEnd" minTickGap={8} />
        <YAxis allowDecimals={false} tick={AXIS} tickLine={false} axisLine={false} width={40} />
        <Tooltip content={<ChartTooltip unit={unit} />} cursor={{ fill: 'var(--chart-hover)' }} />
        <Bar dataKey="count" fill={SERIES} radius={[4, 4, 0, 0]} maxBarSize={36} isAnimationActive={false} />
      </BarChart>
    </ResponsiveContainer>
  )
}

/** Horizontal bars, most common first: for named categories (locations, types) whose labels need room. */
export function RankedBarChart({ data }: { data: Count[] }) {
  const height = Math.max(120, data.length * 32 + 24)
  return (
    <ResponsiveContainer width="100%" height={height}>
      <BarChart data={data} layout="vertical" margin={{ top: 0, right: 24, bottom: 0, left: 8 }} barCategoryGap="25%">
        <CartesianGrid horizontal={false} stroke={GRID} />
        <XAxis type="number" allowDecimals={false} tick={AXIS} tickLine={false} axisLine={false} />
        <YAxis type="category" dataKey="label" tick={AXIS} tickLine={false} axisLine={false} width={130} />
        <Tooltip content={<ChartTooltip unit="report" />} cursor={{ fill: 'var(--chart-hover)' }} />
        <Bar dataKey="count" fill={SERIES} radius={[0, 4, 4, 0]} maxBarSize={22} isAnimationActive={false} />
      </BarChart>
    </ResponsiveContainer>
  )
}
