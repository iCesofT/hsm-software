# ADR 0001: LMK única con plano de datos escalable

| | |
|---|---|
| Estado | Aceptado. Fases 1 a 5 implementadas |
| Fecha | 2026-12-13 |
| Ámbito | `hsm-domain`, `hsm-application`, `hsm-infrastructure`, `hsm-bootstrap`, despliegue |

## Contexto

iCesofT HSM se desplegó primero como una única instancia. `SecurityModuleService` guarda en la memoria del proceso tanto la LMK como la ceremonia de componentes en curso. Para llevarlo a Kubernetes con varias réplicas hay que resolver dos cosas.

**La gestión de la LMK no escala de forma segura.**

- Cada réplica tendría que desellarse por separado, con N custodios por pod y de nuevo tras cada reinicio.
- Con un balanceador, los componentes de una misma ceremonia acaban en pods distintos y la ceremonia nunca se completa.
- Dos pods en `UNINITIALIZED` pueden iniciar ceremonias en paralelo.
- `POST /security-module/seal` solo sella el pod que recibe la petición.

**El camino caliente de cada operación criptográfica es caro.**

1. Abre una transacción.
2. Lee `managed_key` de PostgreSQL.
3. Toma un `ReentrantLock` global para copiar la LMK.
4. Descifra la clave de trabajo con AES-GCM.
5. Ejecuta la operación y confirma la transacción.

La consulta a la base de datos y el lock global limitan el rendimiento mucho antes que la criptografía.

Requisito del negocio: **una única LMK y un único punto de gestión, aunque se levanten muchos nodos.**

## Decisión

Separar el HSM en un **plano de control** único y un **plano de datos** que escala en horizontal. Los dos se construyen con la misma imagen y el mismo código.

```
 Custodios / administradores ──► hsm-control (1 réplica)
                                   ceremonia, sellado, claves, usuarios, auditoría
                                        │ escribe            ▲ LMK cifrada con ML-KEM (fase 4)
                                   PostgreSQL ── cluster_epoch ──┐
                                        │ lee                     ▼
 Clientes de pago ──► Service ──► hsm-crypto × N (HPA)
                                   cifrado, MAC, PIN, firma; caché de claves en memoria
```

### Unicidad de la LMK

1. **Identidad:** la LMK la identifica el KCV de la fila única de `master_key_descriptor`. Un nodo solo acepta una LMK cuyo KCV coincida.
2. **Creación atómica:** la fila del descriptor tiene clave primaria fija, así que dos ceremonias simultáneas no pueden registrar dos LMK; la segunda recibe un conflicto.
3. **Un único gestor:** solo `hsm-control` (una réplica, sin elección de líder) atiende la ceremonia, el sellado y la gestión de claves (fase 3).
4. **Distribución, no creación:** los nodos del plano de datos nunca forman la LMK. La reciben de un nodo operativo, cifrada con ML-KEM-1024 hacia un par efímero del nodo receptor y con su identidad de Kubernetes verificada (fase 4). Mientras quede un nodo operativo, los custodios solo intervienen en un arranque en frío del clúster entero.

### Propagación entre nodos: épocas en base de datos

La tabla de fila única `cluster_epoch` tiene dos contadores:

| Columna | Se incrementa cuando… | Efecto en cada nodo |
|---|---|---|
| `keys_epoch` | cambia el estado de una clave existente (suspender, reactivar, destruir), en la misma transacción que el cambio | Vacía su caché de claves |
| `seal_epoch` | un administrador sella el HSM, en la misma transacción que el evento de auditoría | Si el nodo se desselló en una época anterior, borra la LMK de memoria |

Cada nodo lee la fila cada `hsm.cluster.sync-interval` (1 s por defecto) mediante `ClusterSynchronizer`.

Se descartó `LISTEN/NOTIFY` de PostgreSQL por tres motivos:

- ata la infraestructura a PostgreSQL, en contra del esquema portable de Liquibase;
- necesita una conexión dedicada fuera del pool;
- pierde notificaciones durante las reconexiones, lo que obligaría a añadir además un TTL.

El sondeo de una fila por nodo y segundo es despreciable, funciona con cualquier motor y es un único mecanismo para claves y sellado.

Un nodo que se desella guarda la `seal_epoch` vigente en ese momento. Solo un sellado posterior lo vuelve a sellar, de modo que no se re-sella por un evento antiguo.

### Camino caliente

| Antes | Después |
|---|---|
| Transacción por operación | Sin transacción: las operaciones criptográficas son de solo lectura |
| `SELECT managed_key` por operación | Caché en memoria de `KeyVault`, con el material **aún cifrado bajo la LMK** |
| `ReentrantLock` global para leer la LMK | Lectura sin bloqueo de una referencia `volatile`, con nueva comprobación tras copiarla |
| AES-GCM por operación | Se mantiene: unos microsegundos, y ninguna clave de trabajo queda en claro en memoria |

La caché se sustituye entera al invalidarse. Una carga que empezó antes de la invalidación escribe en el mapa descartado, así que no puede volver a introducir datos anteriores al cambio. El nodo que hace el cambio vacía su caché en cuanto la transacción confirma; el resto lo hace en el siguiente ciclo de sincronización.

### Perfiles de nodo

El papel de cada nodo lo fija un perfil de Spring (`SPRING_PROFILES_ACTIVE`). Las constantes están en `NodeProfiles`.

| Endpoint | Sin perfil (todo en uno) | `control` | `crypto` |
|---|---|---|---|
| `POST /auth/token` | Sí | Sí | Sí |
| `GET /security-module` | Sí | Sí | Sí |
| `POST /security-module/components` | Sí | Sí | Sí: solo desellado, mientras no exista la fase 4 |
| `POST /security-module/initialization`, `components/random`, `DELETE /ceremony`, `POST /seal` | Sí | Sí | No |
| `/keys/**`, `/users/**`, `/audit-events/**` | Sí | Sí | No |
| `/crypto/**` | Sí | No | Sí |

- **Sin perfil:** el nodo hace las dos funciones. Es el modo de Docker Compose y de desarrollo.
- **Una sola ceremonia:** solo el plano de control puede iniciarla. Además, la clave primaria fija de `master_key_descriptor` rechaza un segundo establecimiento aunque haya dos nodos de control por error.
- **Desellado manual de un nodo `crypto`:** un nodo `crypto` sigue aceptando componentes, pero solo para desellar una LMK ya establecida; el dominio rechaza componentes sin descriptor ni ceremonia iniciada. Con la fase 4 no hace falta en la operación normal: queda como vía de recuperación.
- **Administrador inicial:** `HSM_ADMIN_PASSWORD` solo debe configurarse en el nodo de control.

### Replicación de la LMK entre nodos (fase 4)

```mermaid
sequenceDiagram
    participant N as Nodo sellado
    participant P as Nodo operativo
    participant K as API de Kubernetes
    N->>N: genera un par ML-KEM-1024 efímero
    N->>P: POST /internal/v1/master-key/transfers {token proyectado, clave pública}
    P->>K: TokenReview(token, audiencia icesoft-hsm)
    K-->>P: autenticado, cuenta de servicio y pod
    P->>P: comprueba cuenta permitida y la seal_epoch vigente
    P-->>N: encapsulación + LMK envuelta (HKDF + AES-KWP) + seal_epoch
    N->>N: desencapsula, compara el KCV con master_key_descriptor
    N->>N: OPERATIONAL, recuerda la seal_epoch del emisor
```

- **Descubrimiento:** cada nodo resuelve el Service *headless* `<release>-peers` y pregunta a los nodos uno a uno, cada `hsm.cluster.replication.interval` (5 s por defecto), solo mientras está sellado. Ese Service solo publica pods listos: el nodo de control siempre (su readiness no depende del sellado) y los nodos `crypto` solo cuando están operativos.
- **Identidad:** el nodo que pide envía un token de ServiceAccount **proyectado**, con audiencia `icesoft-hsm` y 10 minutos de validez. El nodo que entrega lo valida con `TokenReview` usando su propio token, gracias a `system:auth-delegator`, y solo acepta las cuentas de `hsm.cluster.replication.allowed-service-accounts`. Se eligió `TokenReview` en lugar de SPIFFE porque no exige desplegar SPIRE ni un service mesh y Kubernetes ya proporciona la identidad del pod.
- **Confidencialidad de la LMK:** la LMK viaja cifrada con ML-KEM-1024 hacia una clave efímera que solo existe en la memoria del nodo que la pidió. Nunca pasa por la base de datos ni queda en un registro.
- **Integridad:** el receptor solo acepta una LMK cuyo KCV coincida con `master_key_descriptor`. Un nodo falso no puede inyectar otra LMK.
- **Sellado:** el emisor comprueba la `seal_epoch` en la base de datos justo antes de entregar. Si hubo un sellado posterior a su propio desellado, se sella y se niega. El receptor adopta la época del emisor, no la que lee él, así que un sellado que se confirme mientras viaja la respuesta también lo alcanza. Un sellado sella todo el clúster hasta que los custodios desellan un nodo; a partir de ahí, los demás lo siguen solos.
- **Auditoría:** cada entrega queda auditada como `MASTER_KEY_REPLICATED`, con la cuenta y el pod del receptor como actor. Las credenciales rechazadas se auditan como `FAILURE`. Las negativas de un nodo sellado no se auditan, porque los nodos sellados se consultan entre sí constantemente.
- **Nodos arrancados antes de la ceremonia:** en cada sincronización, un nodo `UNINITIALIZED` comprueba si ya existe `master_key_descriptor` y pasa a `SEALED` para poder pedir la LMK.

**Vínculo entre el token y el pod que lo presenta.** Un token válido no basta. Tras el `TokenReview`, el nodo que entrega:

1. exige que el token esté ligado a un pod (claims `pod-name` y `pod-uid`); rechaza los tokens emitidos con `kubectl create token`, que no lo están;
2. consulta ese pod en el API de Kubernetes, con permiso `get pods` limitado al namespace mediante un `Role`;
3. exige que el UID del pod coincida, lo que descarta pods borrados o recreados con el mismo nombre;
4. exige que la IP de origen de la conexión sea una de las IP del pod.

Un token interceptado y reutilizado desde otro pod se rechaza aunque esté vigente. El rechazo queda en la auditoría con la IP de origen y en el log con el motivo. La IP de origen es la del socket: no se confía en cabeceras `X-Forwarded-For`. Por eso el canal entre nodos debe ser directo entre pods, sin un proxy de mesh en medio.

**Cifrado del tráfico.** Los tokens, los JWT y los PIN y PAN en claro que reciben los nodos `crypto` viajan por HTTP dentro del clúster. Decisión: **cifrado transparente de la CNI con WireGuard** (Cilium o Calico; en k3s, flannel `wireguard-native`), en lugar de un service mesh.

- **Sin componentes en la ruta:** la CNI cifra en el kernel. Un mesh pondría un proxy que termina el mTLS y ve todo el tráfico en claro, y ese proxy pasaría a formar parte del perímetro del HSM.
- **Cubre todo el tráfico entre nodos**, incluido el de los clientes de pago, sin configurar nada por aplicación.
- **Compatible con el vínculo por IP:** la conexión llega directa desde el pod.
- **Lo que no cubre:** el tráfico entre pods del mismo nodo, que no sale de la máquina. Para observarlo hay que ser root en el nodo, y entonces también se podría leer la memoria de los pods.
- **Cuándo reconsiderar el mesh:** si la organización ya lo opera y exige identidad y autorización por conexión en todos los servicios. En ese caso habría que sustituir la comprobación por IP por la identidad del mesh.

Coste medido de WireGuard: un túnel de kernel entre dos contenedores, con el HSM real detrás y la misma carga k6 alternando la ruta sin cifrar y la ruta por el túnel:

| Carga | Ruta | p50 | p95 | p99 |
|---|---|---|---|---|
| 1000 MAC/s (2 rondas) | Sin cifrar | 0,16 / 0,16 ms | 0,26 / 0,25 ms | 3,78 / 0,96 ms |
| 1000 MAC/s (2 rondas) | WireGuard | 0,23 / 0,23 ms | 1,00 / 0,40 ms | 3,87 / 1,83 ms |
| 3000 MAC/s | Sin cifrar | 0,18 ms | 0,41 ms | 1,47 ms |
| 3000 MAC/s | WireGuard | 0,21 ms | 0,49 ms | 1,78 ms |

WireGuard añade entre 30 y 70 µs a la mediana. En la p99, la diferencia es menor que la variación entre dos rondas idénticas sin cifrar. No hubo errores y el caudal fue el mismo. Los dos contenedores compartían máquina, así que esto mide el coste del cifrado, no el de una red real entre nodos, que es igual con o sin WireGuard.

### Despliegue en Kubernetes (fase 5)

El chart `deploy/helm/icesoft-hsm` crea:

| Recurso | Configuración |
|---|---|
| `StatefulSet` `<release>-control` | 1 réplica, perfil `control`; readiness `/actuator/health/readiness` |
| `Deployment` `<release>-crypto` | Perfil `crypto`; readiness `/actuator/health/operational`; `maxUnavailable: 0`; reparto por zona y nodo |
| `HorizontalPodAutoscaler` | Escala los nodos `crypto` por CPU (65 %, 2 a 10 réplicas por defecto) |
| `PodDisruptionBudget` | Al menos 1 nodo `crypto` disponible |
| `Service` `-control`, `-crypto`, `-peers` (headless), `-web` | Control y consola; tráfico criptográfico; descubrimiento entre nodos; consola web |
| `ServiceAccount` + `ClusterRoleBinding` a `system:auth-delegator` | Permite hacer `TokenReview` |
| `Role` + `RoleBinding` con `get pods` en el namespace | Permite comprobar la IP y el UID del pod que pide la LMK |
| `NetworkPolicy` | Solo los nodos HSM, la consola y `networkPolicy.cryptoClients` llegan al puerto 8080 de los nodos |
| `Deployment` `<release>-web` + `Ingress` opcional | nginx envía `/api/v1/crypto/` al Service `-crypto` y el resto del API a `-control` |

Endurecimiento de los pods:

- no root, `readOnlyRootFilesystem`, `capabilities: drop ALL`, `seccomp RuntimeDefault`;
- `/tmp` en memoria;
- `-XX:-CreateCoredumpOnCrash -XX:+DisableAttachMechanism`, para que la LMK no acabe en un volcado ni se pueda extraer adjuntándose a la JVM;
- `requests` iguales a `limits`.

Los secretos no se ponen en `values.yaml`: el chart exige un `Secret` existente (`existingSecret`). PostgreSQL no forma parte del chart; se recomienda un operador como CloudNativePG o un servicio gestionado.

### Resultados de carga

`load/crypto-mac.js` (k6) se ejecutó contra **un solo nodo** en un portátil, con k6, la JVM y PostgreSQL en la misma máquina, así que las cifras son orientativas:

| Carga | Peticiones | p99 | Errores |
|---|---|---|---|
| 1000 MAC AES-CMAC/s, 30 s | 30 003 | 0,98 ms | 0 % |
| 5000 MAC AES-CMAC/s, 20 s | 99 933 | 1,7 ms | 0 % |

Durante 10 000 operaciones, PostgreSQL registró solo 7 lecturas de `managed_key`, la mayoría de la creación de la clave del propio script. La caché elimina el acceso a la base de datos en el camino caliente.

### Verificación en Kubernetes

El chart se desplegó en k3s 1.35 (Rancher Desktop): un nodo de control, entre 2 y 3 nodos `crypto`, la consola y un PostgreSQL de prueba.

| Prueba | Resultado |
|---|---|
| Ceremonia con control dual a través de la consola | La LMK queda establecida; los 2 nodos `crypto` reciben la LMK con `TokenReview` real y pasan a *ready* entre 4 y 9 s después |
| 20 MAC a través de la consola, repartidas entre nodos `crypto` | El mismo resultado en todos: comparten la LMK |
| Pod sin la etiqueta de cliente | La NetworkPolicy bloquea la conexión con los nodos de control y `crypto` |
| Pod con un token proyectado válido de otra ServiceAccount y la audiencia correcta | `403`; el intento queda auditado como `FAILURE` |
| Token real robado a un nodo `crypto` y presentado desde otro pod | `403`: la IP de origen no es la del pod del token |
| Token de la ServiceAccount del HSM emitido con `kubectl create token` | `403`: no está ligado a un pod |
| Reinicio del nodo de control | Arranca `SEALED` y recupera la LMK de un nodo `crypto` en menos de 0,5 s, sin custodios |
| HPA de 2 a 3 réplicas | El nodo nuevo recibe la LMK menos de 1 s después de arrancar |
| Sellado desde la consola | Los 3 nodos `crypto` salen del Service en 5,3 s y no se desellan solos |
| Desellado del nodo de control por los custodios | Los 3 nodos `crypto` vuelven a *ready* en 4,2 s |
| Cadena de auditoría | Intacta tras todas las pruebas |

Dos correcciones salieron de esta verificación:

- La imagen del servicio usa un UID numérico (`10001`), porque `runAsNonRoot` no puede verificar un usuario por nombre.
- nginx responde `503 application/problem+json` en lugar de `502` cuando no queda ningún nodo `crypto` disponible.

### Salud y readiness

- `/actuator/health/readiness` y `/actuator/health/liveness` no dependen del estado de la LMK, para que los custodios puedan llegar a un nodo sellado.
- El indicador `securityModule` responde `UP` en `OPERATIONAL` y `OUT_OF_SERVICE` en cualquier otro estado. Se publica en el grupo `/actuator/health/operational`, que será la sonda de readiness de `hsm-crypto` en la fase 3.

## Fases

| Fase | Contenido | Estado |
|---|---|---|
| 1 | Operaciones criptográficas sin transacción; LMK sin lock | Hecha |
| 2 | Caché de claves, `cluster_epoch`, sellado del clúster, grupo de salud `operational` | Hecha |
| 3 | Perfiles `control` y `crypto` con la misma imagen; endpoints restringidos por perfil | Hecha |
| 4 | Transporte de la LMK entre nodos con ML-KEM y verificación de identidad con `TokenReview` | Hecha |
| 5 | Chart de Helm, NetworkPolicy, PDB, HPA y prueba de carga con k6 | Hecha |

## Consecuencias

**A favor**

- Las operaciones criptográficas no acceden a la base de datos con la caché caliente, y la LMK se lee sin contención. El rendimiento queda limitado por la CPU y escala con réplicas.
- Una sola LMK con un único gestor. El sellado afecta a todo el clúster.
- No añade dependencias ni código específico de un motor de base de datos.

**En contra y riesgos aceptados**

- **Ventana de propagación:** tras suspender o destruir una clave, los demás nodos pueden usarla durante un intervalo de sincronización como máximo (1 s por defecto). En el nodo que hace el cambio el efecto es inmediato. Si un caso de uso exige cero ventana, hay que reducir el intervalo o enrutar ese cambio por `hsm-control`.
- **Ventana de sellado:** igual que la anterior. Un nodo sigue operando durante un intervalo como máximo tras un sellado iniciado en otro nodo.
- **Base de datos caída:** si la base de datos no responde, los nodos no ven nuevas épocas. Tampoco se pueden hacer cambios en ese tiempo, así que la caché no se desfasa.
- **Seguridad de la fase 4:** la entrega de la LMK entre nodos es la parte más sensible. Depende de la RBAC de Kubernetes: quien pueda crear pods con la ServiceAccount del HSM, o ser root en un nodo, puede obtener la LMK. El vínculo entre token y pod impide reutilizar tokens interceptados; el cifrado de la CNI protege el resto del tráfico.
- **Arranque en frío:** si se paran todos los nodos a la vez, los custodios deben desellar el nodo de control. Es intencionado: la LMK no se guarda en ningún sitio.

## Alternativas descartadas

| Alternativa | Motivo |
|---|---|
| Desellar cada réplica con los custodios | Operativamente inviable con HPA y reinicios |
| Elección de líder en todos los nodos | Más complejidad que una réplica dedicada de control, cuyas operaciones son poco frecuentes |
| Cachear claves de trabajo en claro | Ahorra microsegundos a cambio de tener todas las claves en claro en el heap |
| Guardar la LMK envuelta por un KMS externo (auto-unseal) | Válido, pero traslada la confianza al KMS. Se reconsiderará según la certificación (PCI PIN / PCI HSM) que se persiga |
| Shamir k-de-n en lugar de XOR n-de-n | Mejora la disponibilidad de los custodios; es independiente de esta decisión y queda como mejora futura |
