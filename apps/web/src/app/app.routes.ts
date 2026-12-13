import { Routes } from '@angular/router';

/**
 * Un módulo = una ruta con `loadComponent` = un chunk aparte. Desprender un
 * módulo del front es borrar su carpeta en features/ y su línea de aquí.
 */
export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'inicio' },
  {
    path: 'inicio',
    title: 'Inicio',
    loadComponent: () => import('./features/inicio/inicio-page').then((m) => m.InicioPage),
  },
  {
    path: 'contratos',
    title: 'Contratos',
    loadComponent: () => import('./features/contratos/contratos-page').then((m) => m.ContratosPage),
  },
  {
    path: 'contrato/:id',
    title: 'Contrato',
    loadComponent: () => import('./features/contrato/contrato-page').then((m) => m.ContratoPage),
  },
  {
    path: 'cupo',
    title: 'Presupuesto',
    loadComponent: () => import('./features/cupo/cupo-page').then((m) => m.CupoPage),
  },
  {
    path: 'proveedores',
    title: 'Proveedores',
    loadComponent: () => import('./features/proveedores/proveedores-page').then((m) => m.ProveedoresPage),
  },
  {
    path: 'colusion',
    title: 'Cotizaciones',
    loadComponent: () => import('./features/colusion/colusion-page').then((m) => m.ColusionPage),
  },
  {
    path: 'facturas',
    title: 'Facturas',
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
    path: 'geo',
    title: 'Mapa',
    loadComponent: () => import('./features/geo/geo-page').then((m) => m.GeoPage),
  },
  {
    path: 'entregas',
    title: 'Entregas de ayuda',
    loadComponent: () => import('./features/beneficiarios/entregas-page').then((m) => m.EntregasPage),
  },
  {
    path: 'contrafactual',
    title: 'Máquina del tiempo del sismo',
    loadComponent: () => import('./features/contrafactual/contrafactual-page').then((m) => m.ContrafactualPage),
  },
  {
    path: 'observacion',
    title: 'Observación SECOP',
    loadComponent: () => import('./features/observacion/observacion-page').then((m) => m.ObservacionPage),
  },
  {
    path: 'ataca',
    title: 'Ataca el sistema',
    loadComponent: () => import('./features/ataca/ataca-page').then((m) => m.AtacaPage),
  },
  {
    // Pública: la abre el QR impreso en la orden de entrega (radar ciudadano). App la muestra sin menú ni sesión.
    path: 'confirmar/:token',
    title: '¿Llegó la ayuda?',
    loadComponent: () => import('./features/radar/confirmar-page').then((m) => m.ConfirmarPage),
  },
  {
    // La persona que recibe la ayuda: sus entregas, novedades y casos. Sin menú ni cargo.
    path: 'ciudadania',
    title: 'Su ayuda',
    loadComponent: () => import('./features/ciudadania/ciudadania-page').then((m) => m.CiudadaniaPage),
  },
  { path: '**', redirectTo: 'inicio' },
];
