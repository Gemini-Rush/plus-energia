import { Component, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { IndicatorsStore } from '../../../application/indicators.store';
import { TechnicianPerformance } from '../../../domain/model/contractor-indicators.entity';
import { Sparkline } from '../../../../shared/presentation/components/sparkline/sparkline';
import { PresenceGauge } from '../../../../shared/presentation/components/presence-gauge/presence-gauge';
import { EmptyState } from '../../../../shared/presentation/components/empty-state/empty-state';
import { poll } from '../../../../shared/presentation/utils/polling';
import { longDate, shortDate, todayIso } from '../../../../shared/presentation/utils/format';

type SortKey = 'fullName' | 'attended' | 'pending' | 'rescheduled' | 'absent' | 'presence';

const KPI_META = [
  { key: 'attended', label: 'Atendidos', color: 'var(--st-atendido)', sparkColor: '#1e7b3f', goodWhenUp: true },
  { key: 'pending', label: 'Pendientes', color: 'var(--st-pendiente)', sparkColor: '#8a5a00', goodWhenUp: null },
  { key: 'rescheduled', label: 'Reprogramados', color: 'var(--st-reprogramado)', sparkColor: '#6d4ac2', goodWhenUp: null },
  { key: 'absent', label: 'Ausentes', color: 'var(--st-ausente)', sparkColor: '#b42318', goodWhenUp: false },
] as const;

@Component({
  selector: 'app-summary',
  imports: [RouterLink, Sparkline, PresenceGauge, EmptyState],
  templateUrl: './summary.html',
  styleUrl: './summary.css',
})
export class Summary {
  protected readonly store = inject(IndicatorsStore);
  protected readonly today = longDate(todayIso());
  protected readonly sortKey = signal<SortKey>('presence');
  protected readonly sortDir = signal<1 | -1>(-1);

  protected readonly kpis = computed(() => {
    const data = this.store.data();
    if (!data) return [];
    return KPI_META.map((m) => {
      const value = data.counts[m.key];
      const delta = value - data.previousCounts[m.key];
      const tone = delta === 0 || m.goodWhenUp === null ? 'neutral' : (delta > 0) === m.goodWhenUp ? 'good' : 'bad';
      return { ...m, value, delta, tone, spark: data.sparklines[m.key] };
    });
  });

  protected readonly comparison = computed(() => (this.store.period() === 'DAY' ? 'que ayer' : 'que la semana pasada'));

  protected readonly rangeLabel = computed(() => {
    const d = this.store.data();
    if (!d) return '';
    return d.period === 'DAY' ? shortDate(d.from) : `${shortDate(d.from)} al ${shortDate(d.to)}`;
  });

  /** 8-week trend drawn in a 640x200 box: y = 0..100 %. */
  protected readonly trend = computed(() => {
    const points = this.store.data()?.trend ?? [];
    const x = (i: number) => 40 + i * (580 / Math.max(points.length - 1, 1));
    const y = (v: number) => 176 - v * 1.56;
    const dots = points.map((p, i) => ({ x: x(i), y: p.presence === null ? null : y(p.presence), label: p.label, value: p.presence }));
    const valid = dots.filter((d) => d.y !== null) as { x: number; y: number; label: string; value: number }[];
    const line = valid.map((d) => `${d.x},${d.y}`).join(' ');
    const area = valid.length ? `${line} ${valid.at(-1)!.x},176 ${valid[0].x},176` : '';
    return { dots, line, area, goalY: y(80), baseY: y(10), grid: [0, 50, 100].map((v) => ({ v, y: y(v) })) };
  });

  protected readonly languageTotal = computed(() =>
    (this.store.data()?.languages ?? []).reduce((sum, l) => sum + l.customers, 0));

  protected readonly technicians = computed(() => {
    const rows = [...(this.store.data()?.technicians ?? [])];
    const key = this.sortKey();
    const dir = this.sortDir();
    return rows.sort((a, b) => {
      if (key === 'fullName') return a.fullName.localeCompare(b.fullName) * dir;
      const av = (a[key] as number | null) ?? -1;
      const bv = (b[key] as number | null) ?? -1;
      return (av - bv) * dir;
    });
  });

  protected readonly columns: { key: SortKey; label: string }[] = [
    { key: 'fullName', label: 'Técnico' },
    { key: 'attended', label: 'Atendidos' },
    { key: 'pending', label: 'Pendientes' },
    { key: 'rescheduled', label: 'Reprog.' },
    { key: 'absent', label: 'Ausentes' },
    { key: 'presence', label: 'Presencia' },
  ];

  constructor() {
    poll(() => void this.store.load());
  }

  protected setPeriod(period: 'DAY' | 'WEEK'): void {
    void this.store.load(period);
  }

  protected sortBy(key: SortKey): void {
    if (this.sortKey() === key) this.sortDir.set(this.sortDir() === 1 ? -1 : 1);
    else {
      this.sortKey.set(key);
      this.sortDir.set(key === 'fullName' ? 1 : -1);
    }
  }

  protected ariaSort(key: SortKey): 'ascending' | 'descending' | 'none' {
    if (this.sortKey() !== key) return 'none';
    return this.sortDir() === 1 ? 'ascending' : 'descending';
  }

  protected presenceTone(value: number | null): string {
    if (value === null) return 'var(--line)';
    if (value >= 80) return 'var(--st-atendido)';
    if (value >= 60) return 'var(--blue-600)';
    return 'var(--amber-500)';
  }

  protected deltaText(delta: number): string {
    if (delta === 0) return 'Igual';
    return `${delta > 0 ? '+' : '−'}${Math.abs(delta)}`;
  }

  protected trackTech(_: number, t: TechnicianPerformance): number {
    return t.technicianId;
  }
}
