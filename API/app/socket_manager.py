from fastapi import WebSocket


class ConnectionManager:
    """Tracks multiple active WebSocket connections per authenticated user."""

    def __init__(self):
        self.active_connections: dict[int, set[WebSocket]] = {}

    def connect(self, websocket: WebSocket, user_id: int) -> None:
        self.active_connections.setdefault(user_id, set()).add(websocket)

    def disconnect(self, user_id: int, websocket: WebSocket | None = None) -> None:
        if user_id not in self.active_connections:
            return
        if websocket is None:
            del self.active_connections[user_id]
            return
        self.active_connections[user_id].discard(websocket)
        if not self.active_connections[user_id]:
            del self.active_connections[user_id]

    async def send_personal_message(self, message: dict, user_id: int) -> None:
        sockets = list(self.active_connections.get(user_id, set()))
        for websocket in sockets:
            try:
                await websocket.send_json(message)
            except Exception:
                self.disconnect(user_id, websocket)


manager = ConnectionManager()
