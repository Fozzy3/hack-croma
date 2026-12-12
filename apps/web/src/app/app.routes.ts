import { Routes } from '@angular/router';

/**
 * Un módulo = una ruta con `loadComponent` = un chunk aparte. Desprender un
 * módulo del front es borrar su carpeta en features/ y su línea de aquí.
 */
export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'cupo' },
  {
    path: 'cupo',
    title: 'Cupo de la emergencia',
    loadComponent: () => import('./features/cupo/cupo-page').then((m) => m.CupoPage),
  },
  {
    path: 'proveedores',
    title: 'Proveedores',
    loadComponent: () => import('./features/proveedores/proveedores-page').then((m) => m.ProveedoresPage),
  },
  {
    path: 'facturas',
    title: 'Facturas y pagos',
    loadComponent: () => import('./features/facturas/facturas-page').then((m) => m.FacturasPage),
  },
  {
    path: 'alertas',
    title: 'Alertas',
    loadComponent: () => import('./features/alertas/alertas-page').then((m) => m.AlertasPage),
  },
  {
    path: 'cadena',
    title: 'Auditoría',
    loadComponent: () => import('./features/blockchain/ledger-page').then((m) => m.LedgerPage),
  },
  {
    path: 'ia',
    title: 'Chat con IA',
    loadComponent: () => import('./features/ai/chat-page').then((m) => m.ChatPage),
  },
  {
    path: 'ia/documentos',
    title: 'RAG sobre documentos',
    loadComponent: () => import('./features/ai/rag-page').then((m) => m.RagPage),
  },
  {
    path: 'geo',
    title: 'Geovisor',
    loadComponent: () => import('./features/geo/geo-page').then((m) => m.GeoPage),
  },
  {
    path: 'llamada',
    title: 'Llamada al beneficiario',
    loadComponent: () => import('./features/llamada/llamada-page').then((m) => m.LlamadaPage),
  },
  { path: '**', redirectTo: 'cupo' },
];
