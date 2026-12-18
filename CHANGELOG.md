# Cambios

## 1.0.0-beta

Primera versión pública.

- Terminal-lanzador: abre apps por nombre y ejecuta comandos.
- Una línea con argumentos solo abre una app si coincide exactamente con su nombre; si no, se envía a Linux (p. ej. `ip a`).
- Aviso breve, una sola vez por sesión, cuando Android bloquea netlink (`ip addr`, `ss`).
- Sin rastreadores ni anuncios; permisos mínimos.

Esquema de versiones: 1.0.0-beta, 1.1.0-beta, 1.2.0-beta… y la primera estable será 1.0.0 (sin «-beta»). Las actualizaciones en Android dependen del versionCode, que siempre crece.

Si tenías instalada una versión de prueba anterior, desinstálala antes.
