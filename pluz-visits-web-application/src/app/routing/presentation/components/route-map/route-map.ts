import { afterNextRender, Component, effect, ElementRef, input, OnDestroy, output, viewChild } from '@angular/core';
import * as L from 'leaflet';
import { TechnicianRoute } from '../../../domain/model/technician-route.entity';
import { time12 } from '../../../../shared/presentation/utils/format';

const STATUS_FILL: Record<string, string> = {
  ATENDIDO: '#1e7b3f',
  AUSENTE: '#b42318',
  ATENDIENDO: '#0e7c86',
};

/**
 * Real map (OpenStreetMap data, CARTO light tiles) with each technician's route:
 * a line from his base through the stops in order, numbered pins colored by state
 * and an amber ring on the stop he is heading to.
 */
@Component({
  selector: 'app-route-map',
  template: `<div #map class="map" role="region" aria-label="Mapa de rutas del día"></div>`,
  styles: `
    :host { display: block; }
    .map { width: 100%; height: 100%; min-height: 320px; border-radius: inherit; }
  `,
})
export class RouteMap implements OnDestroy {
  readonly routes = input<TechnicianRoute[]>([]);
  readonly colors = input<Record<number, string>>({});
  readonly focusedTechnicianId = input<number | null>(null);
  readonly stopSelected = output<number>();

  private readonly container = viewChild.required<ElementRef<HTMLDivElement>>('map');
  private map?: L.Map;
  private layer = L.layerGroup();
  private lastFitKey = '';

  constructor() {
    afterNextRender(() => {
      this.map = L.map(this.container().nativeElement, { zoomControl: true, attributionControl: true })
        .setView([-11.99, -77.07], 12);
      L.tileLayer('https://{s}.basemaps.cartocdn.com/rastertiles/voyager/{z}/{x}/{y}{r}.png', {
        maxZoom: 19,
        subdomains: 'abcd',
        attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> &copy; <a href="https://carto.com/attributions">CARTO</a>',
      }).addTo(this.map);
      this.layer.addTo(this.map);
      this.draw();
    });
    effect(() => {
      this.routes();
      this.colors();
      this.focusedTechnicianId();
      this.draw();
    });
  }

  ngOnDestroy(): void {
    this.map?.remove();
  }

  private draw(): void {
    if (!this.map) return;
    this.layer.clearLayers();
    const focused = this.focusedTechnicianId();
    const bounds: L.LatLngExpression[] = [];

    for (const route of this.routes()) {
      const color = this.colors()[route.technicianId] ?? '#1b4db1';
      const dimmed = focused !== null && focused !== route.technicianId;
      const path: L.LatLngExpression[] = [[route.baseLatitude, route.baseLongitude],
        ...route.stops.map((s) => [s.latitude, s.longitude] as L.LatLngExpression)];
      L.polyline(path, { color, weight: dimmed ? 2 : 4, opacity: dimmed ? 0.25 : 0.85, dashArray: route.started ? undefined : '6 8' })
        .addTo(this.layer);
      L.marker([route.baseLatitude, route.baseLongitude], {
        icon: L.divIcon({ className: '', html: '<div class="pluz-base"></div>', iconSize: [16, 16], iconAnchor: [8, 8] }),
        opacity: dimmed ? 0.35 : 1,
        title: `Base de ${route.technicianName}`,
      }).addTo(this.layer);

      route.stops.forEach((stop, i) => {
        const fill = STATUS_FILL[stop.status] ?? color;
        const current = stop.current && route.started;
        const html = `<div class="pluz-pin${current ? ' current' : ''}" style="background:${fill}">${stop.order ?? i + 1}</div>`;
        const marker = L.marker([stop.latitude, stop.longitude], {
          icon: L.divIcon({ className: '', html, iconSize: [28, 28], iconAnchor: [14, 14] }),
          opacity: dimmed ? 0.35 : 1,
          zIndexOffset: current ? 1000 : 0,
          title: stop.customerName,
          keyboard: true,
        });
        const eta = stop.estimatedArrival ? `Llegada estimada ${time12(stop.estimatedArrival)}` : stop.statusLabel;
        marker.bindTooltip(`<strong>${escapeHtml(stop.customerName)}</strong><br>${escapeHtml(route.technicianName)}, parada ${stop.order ?? i + 1}<br>${eta}`,
          { direction: 'top', offset: [0, -12] });
        marker.on('click', () => this.stopSelected.emit(stop.appointmentId));
        marker.addTo(this.layer);
      });

      if (!dimmed) bounds.push(...path);
    }

    const fitKey = `${focused}|${this.routes().map((r) => r.technicianId + ':' + r.stops.length).join(',')}`;
    if (bounds.length && fitKey !== this.lastFitKey) {
      this.map.fitBounds(L.latLngBounds(bounds), { padding: [36, 36], maxZoom: 15 });
      this.lastFitKey = fitKey;
    }
  }
}

function escapeHtml(value: string): string {
  return value.replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[c]!);
}
