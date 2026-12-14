FROM node:26-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY . .
RUN npx ng build --configuration production

FROM nginxinc/nginx-unprivileged:1.29-alpine
ENV HSM_API_UPSTREAM=hsm-service:8080 \
    HSM_CRYPTO_UPSTREAM=hsm-service:8080
COPY default.conf.template /etc/nginx/templates/default.conf.template
COPY --from=build /app/dist/hsm-web/browser /usr/share/nginx/html
EXPOSE 8080
