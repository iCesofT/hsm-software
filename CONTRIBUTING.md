# Cómo contribuir

Gracias por tu interés en iCesofT HSM.

## Antes de empezar

- Para cambios grandes, abre primero un issue y comenta el enfoque.
- Los fallos de seguridad **no** se comunican en issues públicos: sigue [SECURITY.md](SECURITY.md).

## Entorno

JDK 25, Maven 3.9 o superior, Node 22 y Docker (los tests de integración usan Testcontainers).

```bash
mvn verify                                     # backend: unitarios e integración
cd hsm-web && npm ci && npm test && npx ng build   # consola web
helm lint deploy/helm/icesoft-hsm --set existingSecret=x --set database.url=y
```

## Convenciones

- **Arquitectura hexagonal:** `hsm-domain`, `hsm-application` y `hsm-crypto-jca` no dependen de Spring. Maven impide romper esa dirección.
- **Sin comentarios en el código:** la intención se expresa con nombres, estructura y tests; el porqué va en el mensaje de commit o en una ADR (`docs/adr`).
- **Tests:** todo cambio de comportamiento lleva su test. Los cambios criptográficos llevan vectores de una norma o RFC.
- **Commits:** [Conventional Commits](https://www.conventionalcommits.org/) (`feat:`, `fix:`, `docs:`…).
- **Decisiones de arquitectura:** las relevantes se documentan como ADR en `docs/adr`.

## Licencia de las contribuciones

El proyecto se publica bajo [AGPL-3.0-or-later](LICENSE). Al enviar una contribución aceptas que se distribuya bajo esa misma licencia. Firma tus commits con `git commit -s` ([Developer Certificate of Origin](https://developercertificate.org/)).
