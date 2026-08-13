import os
from dotenv import load_dotenv
from fastapi import FastAPI
from fastapi.staticfiles import StaticFiles
from fastapi.middleware.cors import CORSMiddleware

# 1. Import BOTH routers from your app.routers package
from app.routers import auth, posts
from app.auth import SECRET_KEY, ALGORITHM
from app.auth import jwt, JWTError
from app.socket_manager import manager
from fastapi import WebSocket, WebSocketDisconnect, Query
load_dotenv()

UPLOAD_DIR = "uploads"
os.makedirs(UPLOAD_DIR, exist_ok=True)

app = FastAPI(title="Professional Blog API")

# Mount static files
app.mount("/uploads", StaticFiles(directory=UPLOAD_DIR), name="uploads")

# 2. INCLUDE THE ROUTERS HERE (This was missing!)
app.include_router(auth.router)
app.include_router(posts.router)
app.add_middleware(
    CORSMiddleware,
    allow_origins=["http://localhost:3000", "*"], 
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"], 
)

@app.websocket("/ws/notifications")
async def websocket_endpoint(websocket: WebSocket, token: str = Query(...)):
    # 1. Accept immediately to prevent 403 Forbidden
    await websocket.accept()
    
    try:
        # 2. Decode token manually
        payload = jwt.decode(token, SECRET_KEY, algorithms=[ALGORITHM])
        user_id = payload.get("user_id") 
        
        if user_id is None:
            await websocket.close(code=1008)
            return
            
    except JWTError:
        await websocket.close(code=1008)
        return

    # 3. Connect to manager
    manager.connect(websocket, user_id)
    
    try:
        # 4. Keep connection alive
        while True:
            data = await websocket.receive_text()
    except WebSocketDisconnect:
        manager.disconnect(user_id)


@app.get("/")
async def read_root():
  return {"message": "Radhe Radhe Brijwale"}