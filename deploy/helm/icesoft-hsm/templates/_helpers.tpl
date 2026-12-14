{{- define "hsm.fullname" -}}
{{- if contains .Chart.Name .Release.Name -}}
{{- .Release.Name | trunc 50 | trimSuffix "-" -}}
{{- else -}}
{{- printf "%s-%s" .Release.Name .Chart.Name | trunc 50 | trimSuffix "-" -}}
{{- end -}}
{{- end -}}

{{- define "hsm.labels" -}}
app.kubernetes.io/name: {{ .Chart.Name }}
app.kubernetes.io/instance: {{ .Release.Name }}
app.kubernetes.io/version: {{ .Chart.AppVersion | quote }}
app.kubernetes.io/managed-by: {{ .Release.Service }}
helm.sh/chart: {{ printf "%s-%s" .Chart.Name .Chart.Version }}
{{- end -}}

{{- define "hsm.selector" -}}
app.kubernetes.io/name: {{ .root.Chart.Name }}
app.kubernetes.io/instance: {{ .root.Release.Name }}
app.kubernetes.io/component: {{ .component }}
{{- end -}}

{{- define "hsm.nodeSelector" -}}
app.kubernetes.io/name: {{ .Chart.Name }}
app.kubernetes.io/instance: {{ .Release.Name }}
icesoft-hsm/node: "true"
{{- end -}}

{{- define "hsm.serviceAccountName" -}}
{{ include "hsm.fullname" . }}
{{- end -}}

{{- define "hsm.peers" -}}
{{ include "hsm.fullname" . }}-peers.{{ .Release.Namespace }}.svc.cluster.local
{{- end -}}

{{- define "hsm.secret" -}}
{{- required "existingSecret must name a Secret with jwt-secret, database-password and admin-password" .Values.existingSecret -}}
{{- end -}}

{{- define "hsm.node" -}}
{{- $root := .root -}}
{{- $values := .values -}}
metadata:
  labels:
    {{- include "hsm.labels" $root | nindent 4 }}
    {{- include "hsm.selector" (dict "root" $root "component" .component) | nindent 4 }}
    icesoft-hsm/node: "true"
spec:
  serviceAccountName: {{ include "hsm.serviceAccountName" $root }}
  automountServiceAccountToken: true
  enableServiceLinks: false
  {{- with $root.Values.imagePullSecrets }}
  imagePullSecrets:
    {{- toYaml . | nindent 4 }}
  {{- end }}
  securityContext:
    runAsNonRoot: true
    seccompProfile:
      type: RuntimeDefault
  {{- with $values.nodeSelector }}
  nodeSelector:
    {{- toYaml . | nindent 4 }}
  {{- end }}
  {{- with $values.tolerations }}
  tolerations:
    {{- toYaml . | nindent 4 }}
  {{- end }}
  {{- if eq .component "crypto" }}
  topologySpreadConstraints:
    - maxSkew: 1
      topologyKey: topology.kubernetes.io/zone
      whenUnsatisfiable: ScheduleAnyway
      labelSelector:
        matchLabels:
          {{- include "hsm.selector" (dict "root" $root "component" "crypto") | nindent 10 }}
    - maxSkew: 1
      topologyKey: kubernetes.io/hostname
      whenUnsatisfiable: ScheduleAnyway
      labelSelector:
        matchLabels:
          {{- include "hsm.selector" (dict "root" $root "component" "crypto") | nindent 10 }}
  {{- end }}
  containers:
    - name: hsm
      image: "{{ $root.Values.image.repository }}:{{ $root.Values.image.tag }}"
      imagePullPolicy: {{ $root.Values.image.pullPolicy }}
      ports:
        - name: http
          containerPort: 8080
      env:
        - name: SPRING_PROFILES_ACTIVE
          value: {{ .component }}
        - name: JAVA_TOOL_OPTIONS
          value: "-XX:-CreateCoredumpOnCrash -XX:+DisableAttachMechanism"
        - name: DATABASE_URL
          value: {{ required "database.url is required" $root.Values.database.url | quote }}
        - name: DATABASE_USERNAME
          value: {{ $root.Values.database.username | quote }}
        - name: DATABASE_PASSWORD
          valueFrom:
            secretKeyRef: { name: {{ include "hsm.secret" $root }}, key: database-password }
        - name: HSM_JWT_SECRET
          valueFrom:
            secretKeyRef: { name: {{ include "hsm.secret" $root }}, key: jwt-secret }
        {{- if eq .component "control" }}
        - name: HSM_ADMIN_USERNAME
          value: {{ $root.Values.admin.username | quote }}
        - name: HSM_ADMIN_ROLES
          value: {{ $root.Values.admin.roles | quote }}
        - name: HSM_ADMIN_PASSWORD
          valueFrom:
            secretKeyRef: { name: {{ include "hsm.secret" $root }}, key: admin-password }
        {{- end }}
        - name: HSM_CLUSTER_SYNC_INTERVAL
          value: {{ $root.Values.cluster.syncInterval | quote }}
        - name: HSM_REPLICATION_ENABLED
          value: "true"
        - name: HSM_REPLICATION_PEERS
          value: {{ include "hsm.peers" $root | quote }}
        - name: HSM_REPLICATION_ALLOWED_SERVICE_ACCOUNTS
          value: "system:serviceaccount:{{ $root.Release.Namespace }}:{{ include "hsm.serviceAccountName" $root }}"
        - name: HSM_CLUSTER_REPLICATION_INTERVAL
          value: {{ $root.Values.cluster.replicationInterval | quote }}
        - name: HSM_CLUSTER_REPLICATION_AUDIENCE
          value: {{ $root.Values.cluster.tokenAudience | quote }}
      resources:
        {{- toYaml $values.resources | nindent 8 }}
      securityContext:
        allowPrivilegeEscalation: false
        readOnlyRootFilesystem: true
        capabilities:
          drop: ["ALL"]
      startupProbe:
        httpGet: { path: /actuator/health/liveness, port: http }
        periodSeconds: 5
        failureThreshold: 30
      livenessProbe:
        httpGet: { path: /actuator/health/liveness, port: http }
        periodSeconds: 10
      readinessProbe:
        httpGet:
          path: {{ if eq .component "crypto" }}/actuator/health/operational{{ else }}/actuator/health/readiness{{ end }}
          port: http
        periodSeconds: 2
        failureThreshold: 2
      volumeMounts:
        - name: tmp
          mountPath: /tmp
        - name: hsm-token
          mountPath: /var/run/secrets/icesoft-hsm
          readOnly: true
  volumes:
    - name: tmp
      emptyDir:
        medium: Memory
        sizeLimit: 64Mi
    - name: hsm-token
      projected:
        sources:
          - serviceAccountToken:
              path: token
              audience: {{ $root.Values.cluster.tokenAudience | quote }}
              expirationSeconds: {{ $root.Values.cluster.tokenExpirationSeconds }}
{{- end -}}
