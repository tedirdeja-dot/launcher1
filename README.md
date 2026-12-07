# Lanzador v2

## Compilar
Sube todo (incluida `.github`) a un repositorio **privado**; Actions genera el APK.
`app/launcher.keystore` (contraseña `lanzador`) mantiene la misma firma entre compilaciones.
Es una clave para uso personal: no publiques la app con ella.
Si tenías instalada la v1, desinstálala antes.

## Uso
- Pulsación larga en fondo: widgets, fondo de pantalla, ajustes
- Arrastrar una app sobre otra: carpeta. Dentro, "Editar" para renombrar o sacar apps
- Pulsación larga en widget: mover, redimensionar, cambiar de página, quitar
- Deslizar arriba: cajón de apps
- Puntos de notificación: Ajustes > Conceder acceso a notificaciones
- Accesos directos de apps: solo si es el lanzador predeterminado

## No incluido
Panel Discover, perfil de trabajo, fijar accesos directos desde otras apps, tiempo y eventos.
