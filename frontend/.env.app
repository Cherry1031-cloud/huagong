# App shell (Capacitor / HarmonyOS WebView) build.
# Replace with your production HTTPS API before packaging.
VITE_SERVICE_BASE_URL=https://erp.example.com/api/v1
VITE_HTTP_PROXY=N
VITE_ROUTER_HISTORY_MODE=hash

# 审批服务显式切流；留空继续走单体 /api/v1/approvals
VITE_APPROVAL_API_URL=
