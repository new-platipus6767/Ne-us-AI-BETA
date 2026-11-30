# NE><US AI — Versión Web (Liquid Glass · Tema Claro Azul)

Esta carpeta contiene todos los archivos necesarios para ejecutar la versión web de **NE><US AI**, adaptada desde el código fuente de la aplicación Android con tema claro azul predeterminado y barra inferior flotante estilo **Liquid Glass**.

## Archivos incluidos
- `index.html`: Estructura principal (pantalla de acceso con el logotipo circular por defecto + logotipo enmarcado, Chat multimodal con drag & drop, Archivo, Studio de código con Live Preview, Ajustes y barra inferior flotante Liquid Glass).
- `styles.css`: Estilos completos con `backdrop-filter`, reflejos especulares Liquid Glass, tema claro azul por defecto y soporte para modo oscuro y acentos.
- `app.js`: Lógica completa de pestañas, historial en `localStorage`, arrastrar y soltar imágenes/archivos, dictado por voz, visor de código en vivo y conexión opcional con Gemini API.
- `manifest.webmanifest` y `sw.js`: Soporte PWA instalable y caché offline.
- `assets/`: Logotipos vectoriales (`nexus_logo.svg`, `nexus_logo.svj`, `nexus_logo_vertical.svg`) y el logotipo circular de acceso (`ic_nexus_brand_logo.jpg`).

## Cómo abrirla en tu PC o servidor
1. Abre esta carpeta en un servidor estático (recomendado para Service Worker y SVG):
   ```bash
   npx serve "NEXUS AI-web"
   ```
   o con Python:
   ```bash
   python3 -m http.server 8080 --directory "NEXUS AI-web"
   ```
2. Abre `http://localhost:8080` en tu navegador.
