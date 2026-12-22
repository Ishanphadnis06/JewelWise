FROM nginx:1.27-alpine

RUN rm -f /etc/nginx/conf.d/default.conf

COPY . /usr/share/nginx/html/
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY docker-entrypoint.sh /docker-entrypoint.d/40-jewelwise-env.sh

RUN chmod +x /docker-entrypoint.d/40-jewelwise-env.sh \
    && touch /etc/nginx/conf.d/jewelwise-api-proxy.inc

EXPOSE 80

HEALTHCHECK --interval=30s --timeout=5s --start-period=10s --retries=3 \
  CMD wget -qO- "http://127.0.0.1:80/index.html" >/dev/null || exit 1
