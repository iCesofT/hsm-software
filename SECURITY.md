# Política de seguridad

iCesofT HSM gestiona claves criptográficas, así que un fallo de seguridad puede tener un impacto alto. Gracias por comunicarlo de forma responsable.

## Cómo comunicar una vulnerabilidad

**No abras un issue público.** Usa los avisos de seguridad privados de GitHub: pestaña **Security** del repositorio → **Report a vulnerability**.

Incluye, si puedes:

- versión o commit afectado;
- descripción del fallo y su impacto (por ejemplo, exposición de la LMK o de claves de trabajo, elusión del control dual o de la auditoría);
- pasos o código para reproducirlo.

Confirmaremos la recepción, acordaremos contigo un plazo de corrección y te citaremos en el aviso publicado, salvo que prefieras el anonimato.

## Versiones con soporte

Solo la última versión publicada en la rama `main` recibe correcciones de seguridad.

## Alcance y límites conocidos

iCesofT HSM es un **HSM software**: no tiene certificación FIPS 140-3 ni PCI PTS HSM, y no ofrece la protección física de un HSM hardware. Las claves en claro existen en la memoria de la JVM mientras se usan. Antes de usarlo en producción, revisa las limitaciones del [README](README.md#limitaciones-conocidas-y-siguientes-pasos) y los riesgos aceptados en la [ADR 0001](docs/adr/0001-lmk-unica-y-plano-de-datos-escalable.md).

Estas limitaciones documentadas no se consideran vulnerabilidades, salvo que encuentres una forma de explotarlas que vaya más allá de lo descrito.
