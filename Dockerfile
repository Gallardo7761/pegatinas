# syntax=docker/dockerfile:1
FROM denoland/deno:2.9.9 AS build
WORKDIR /src
COPY package.json deno.lock ./
RUN deno install --frozen
COPY index.html vite.config.js .env.production ./
COPY public/ public/
COPY src/ src/
RUN deno run -A npm:vite build

FROM nginx:1.30-alpine
COPY nginx/default.conf /etc/nginx/conf.d/default.conf
COPY --from=build /src/dist /usr/share/nginx/html
EXPOSE 80
HEALTHCHECK --interval=30s --timeout=5s CMD wget -qO /dev/null http://127.0.0.1/ || exit 1
