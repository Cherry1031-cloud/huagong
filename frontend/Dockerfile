FROM node:22-alpine AS build
WORKDIR /app
RUN apk add --no-cache git && corepack enable
COPY . .
RUN pnpm install --frozen-lockfile
RUN pnpm build

FROM nginx:1.27-alpine
RUN addgroup -S app \
    && adduser -S -G app app \
    && mkdir -p /var/cache/nginx /var/run \
    && chown -R app:app /var/cache/nginx /var/run
COPY docker/nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html
RUN chown -R app:app /usr/share/nginx/html /etc/nginx/conf.d /var/log/nginx
USER app
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=5s --retries=5 \
    CMD wget -qO- http://127.0.0.1:8080/ >/dev/null || exit 1
