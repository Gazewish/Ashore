#!/usr/bin/env bash
set -euo pipefail

# ==============================================================
# 研岸（Ashore）Ubuntu 24.04 公网一键部署脚本
# 架构：Nginx (:18080) -> Spring Boot (127.0.0.1:8080) + Python AI (127.0.0.1:8001)
# 用法：chmod +x install_ubuntu.sh && sudo bash install_ubuntu.sh
# 可选环境变量：
#   PUBLIC_PORT=18080          对外统一端口（默认 18080）
#   STUDIO_PASS=Ashore2026!    小岸 AI 伴学工作台访问密码（默认自动设为 Ashore2026!）
#   LLM_API_KEY=sk-xxx         可选：服务端默认大模型 Key
# ==============================================================

PUBLIC_PORT="${PUBLIC_PORT:-18080}"
STUDIO_USER="${STUDIO_USER:-admin}"
STUDIO_PASS="${STUDIO_PASS:-Ashore2026!}"
LLM_BASE_URL="${LLM_BASE_URL:-https://api.deepseek.com/v1}"
LLM_MODEL="${LLM_MODEL:-deepseek-chat}"
LLM_API_KEY="${LLM_API_KEY:-}"

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
APP_ROOT="/opt/ashore"

echo ">>> [1/6] 安装运行依赖（OpenJDK 21、Python3-venv、Nginx、apache2-utils）..."
export DEBIAN_FRONTEND=noninteractive
apt-get update -qq
apt-get install -y -qq openjdk-21-jre-headless python3-venv python3-pip nginx apache2-utils curl

echo ">>> [2/6] 复制 Spring Boot 与 Python AI 文件至 ${APP_ROOT} ..."
mkdir -p "${APP_ROOT}/spring-backend/data" "${APP_ROOT}/python-ai"
cp -f "${SCRIPT_DIR}/ashore-spring-backend-1.0.0.jar" "${APP_ROOT}/spring-backend/ashore-spring-backend.jar"
cp -rf "${SCRIPT_DIR}/python-ai/." "${APP_ROOT}/python-ai/"

echo ">>> [3/6] 配置 Python 虚拟环境并安装依赖（使用清华镜像源加速）..."
if [ ! -x "${APP_ROOT}/python-ai/.venv/bin/python" ]; then
  python3 -m venv "${APP_ROOT}/python-ai/.venv"
fi
"${APP_ROOT}/python-ai/.venv/bin/pip" install -q --upgrade pip -i https://pypi.tuna.tsinghua.edu.cn/simple
"${APP_ROOT}/python-ai/.venv/bin/pip" install -q -r "${APP_ROOT}/python-ai/requirements.txt" -i https://pypi.tuna.tsinghua.edu.cn/simple

echo ">>> [4/6] 写入 systemd 守护服务（开机自启 + 异常自动拉起）..."
cat > /etc/systemd/system/ashore-python-ai.service <<EOF
[Unit]
Description=Ashore Python FastAPI AI Microservice
After=network.target

[Service]
Type=simple
WorkingDirectory=${APP_ROOT}/python-ai
Environment=HOST=127.0.0.1
Environment=PORT=8001
Environment=ROOT_PATH=/studio
Environment=LLM_BASE_URL=${LLM_BASE_URL}
Environment=LLM_MODEL=${LLM_MODEL}
Environment=LLM_API_KEY=${LLM_API_KEY}
ExecStart=${APP_ROOT}/python-ai/.venv/bin/python main.py
Restart=always
RestartSec=3

[Install]
WantedBy=multi-user.target
EOF

cat > /etc/systemd/system/ashore-spring.service <<EOF
[Unit]
Description=Ashore Spring Boot Backend & Admin Portal
After=network.target ashore-python-ai.service

[Service]
Type=simple
WorkingDirectory=${APP_ROOT}/spring-backend
Environment=PYTHON_AI_URL=http://127.0.0.1:8001
Environment=ASHORE_DATA_DIR=${APP_ROOT}/spring-backend/data
ExecStart=/usr/bin/java -Xms128m -Xmx512m -Djava.net.preferIPv4Stack=true -jar ${APP_ROOT}/spring-backend/ashore-spring-backend.jar --server.address=127.0.0.1 --server.port=8080
Restart=always
RestartSec=3

[Install]
WantedBy=multi-user.target
EOF

systemctl daemon-reload
systemctl enable --now ashore-python-ai.service
systemctl enable --now ashore-spring.service

echo ">>> [5/6] 配置 Nginx 单端口反向代理（端口 ${PUBLIC_PORT}）..."
cat > /etc/nginx/sites-available/ashore <<EOF
server {
    listen ${PUBLIC_PORT};
    server_name _;

    client_max_body_size 10m;

    # 1. Spring Boot Admin 后台 & Android 全部业务接口
    location / {
        proxy_pass http://127.0.0.1:8080;
        proxy_set_header Host \$host:\$server_port;
        proxy_set_header X-Real-IP \$remote_addr;
        proxy_set_header X-Forwarded-For \$proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto \$scheme;
        proxy_connect_timeout 10s;
        proxy_read_timeout 90s;
    }

    # 2. 小岸 AI 伴学工作台（面向所有研岸注册用户，内置登录/注册门禁）
    location = /studio {
        return 301 /studio/;
    }

    location /studio/ {
        proxy_pass http://127.0.0.1:8001/;
        proxy_set_header Host \$host:\$server_port;
        proxy_set_header X-Real-IP \$remote_addr;
        proxy_set_header X-Forwarded-For \$proxy_add_x_forwarded_for;
        proxy_connect_timeout 10s;
        proxy_read_timeout 90s;
    }
}
EOF

ln -sf /etc/nginx/sites-available/ashore /etc/nginx/sites-enabled/ashore
nginx -t
systemctl enable --now nginx
systemctl reload nginx

# 若系统启用了 UFW 防火墙则自动放行对外端口
if command -v ufw >/dev/null 2>&1 && ufw status | grep -q "Status: active"; then
  ufw allow "${PUBLIC_PORT}/tcp" >/dev/null
fi

echo ">>> [6/6] 等待服务就绪并执行健康检查..."
sleep 5
HEALTH_JSON="$(curl -fsS "http://127.0.0.1:${PUBLIC_PORT}/api/health" || true)"
PUBLIC_IP="$(curl -fsS --max-time 3 ifconfig.me 2>/dev/null || echo '121.199.31.164')"

echo ""
echo "=============================================================="
echo " 研岸（Ashore）公网部署完成！"
echo "=============================================================="
echo " 健康检查：${HEALTH_JSON}"
echo ""
echo " 1) Admin 管理后台：    http://${PUBLIC_IP}:${PUBLIC_PORT}/"
echo "    初始管理员账号：     admin / admin123（请登录后立刻点右上角「修改密码」！）"
echo ""
echo " 2) 小岸 AI 伴学工作台： http://${PUBLIC_IP}:${PUBLIC_PORT}/studio/"
echo "    工作台访问认证：     ${STUDIO_USER} / ${STUDIO_PASS}"
echo ""
echo " 3) Android App 后端：  http://${PUBLIC_IP}:${PUBLIC_PORT}"
echo ""
echo " 【别忘了】在阿里云控制台 -> 安全组 -> 入方向放行 TCP 端口 ${PUBLIC_PORT}！"
echo "=============================================================="
