FROM nginx:alpine
RUN apk add --no-cache gettext
COPY index.html /usr/share/nginx/html/index.html
EXPOSE 80
CMD sh -c 'cat <<NGINX > /etc/nginx/conf.d/default.conf
server {
    listen 80;
    location / {
        root /usr/share/nginx/html;
        index index.html;
        try_files \$uri \$uri/ /index.html;
    }
    location /api/ {
        proxy_pass http://backend-service:8080/api/;
        proxy_http_version 1.1;
        proxy_set_header Host \$host;
    }
}
NGINX
exec nginx -g "daemon off;"'
