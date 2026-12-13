import pytest

from app.core import storage
from app.core.config import settings
from app.routers import firebase_events, posts as posts_router, users as users_router
from tests.test_api_phase1 import auth_headers, signup_user


@pytest.mark.asyncio
async def test_health_flags_and_local_media_upload(client):
    health = await client.get("/health")
    assert health.status_code == 200
    body = health.json()
    assert body["status"] == "ok"
    assert "firebase_enabled" in body
    assert "cloudinary_enabled" in body

    u = (await signup_user(client, "media_user", "media@example.com")).json()
    h = auth_headers(u["access_token"])

    png_bytes = b"\x89PNG\r\n\x1a\n\x00\x00\x00\rIHDR"
    up_res = await client.post(
        "/media/upload?folder=posts",
        headers=h,
        files={"file": ("demo.png", png_bytes, "image/png")},
    )
    assert up_res.status_code == 201
    assert up_res.json()["storage"] == "local"
    assert up_res.json()["url"].startswith("/uploads/")

    av_res = await client.post(
        "/users/me/avatar",
        headers=h,
        files={"file": ("avatar.png", png_bytes, "image/png")},
    )
    assert av_res.status_code == 200
    assert av_res.json()["profile_pic"].startswith("/uploads/")
    assert av_res.json()["user"]["profile_pic"] == av_res.json()["profile_pic"]


@pytest.mark.asyncio
async def test_cloudinary_signature_and_upload_mocked(client, monkeypatch):
    u = (await signup_user(client, "cloud_user", "cloud@example.com")).json()
    h = auth_headers(u["access_token"])

    # Unconfigured returns 503
    unconf = await client.post("/media/cloudinary-signature", headers=h)
    assert unconf.status_code == 503

    monkeypatch.setattr(settings, "CLOUDINARY_CLOUD_NAME", "demo_cloud")
    monkeypatch.setattr(settings, "CLOUDINARY_API_KEY", "12345")
    monkeypatch.setattr(settings, "CLOUDINARY_API_SECRET", "supersecret")

    sig_res = await client.post("/media/cloudinary-signature?folder=avatars", headers=h)
    assert sig_res.status_code == 200
    sig_data = sig_res.json()
    assert sig_data["cloud_name"] == "demo_cloud"
    assert sig_data["folder"] == "blogram/avatars"
    assert len(sig_data["signature"]) == 40

    class DummyResp:
        status_code = 200

        def json(self):
            return {"secure_url": "https://res.cloudinary.com/demo_cloud/image/upload/v1/x.png"}

    class DummyAsyncClient:
        def __init__(self, *args, **kwargs):
            pass

        async def __aenter__(self):
            return self

        async def __aexit__(self, exc_type, exc, tb):
            return False

        async def post(self, url, data=None, files=None):
            return DummyResp()

    monkeypatch.setattr(storage.httpx, "AsyncClient", DummyAsyncClient)

    png_bytes = b"\x89PNG\r\n\x1a\n\x00\x00\x00\rIHDR"
    up_res = await client.post(
        "/media/upload?folder=posts",
        headers=h,
        files={"file": ("cloud.png", png_bytes, "image/png")},
    )
    assert up_res.status_code == 201
    assert up_res.json()["storage"] == "cloudinary"
    assert up_res.json()["url"].startswith("https://res.cloudinary.com/")


@pytest.mark.asyncio
async def test_explore_people_and_open_to_feed_filter(client):
    u1 = (
        await signup_user(
            client,
            "mentor_dev",
            "mentor@example.com",
            skills=["Python", "FastAPI", "PostgreSQL"],
            preferred_hashtags=["#FastAPI", "#Mentorship"],
        )
    ).json()
    u2 = (
        await signup_user(
            client,
            "seeker_dev",
            "seeker@example.com",
            skills=["React Native", "TypeScript"],
            preferred_hashtags=["#ReactNative"],
        )
    ).json()

    h1 = auth_headers(u1["access_token"])
    h2 = auth_headers(u2["access_token"])

    await client.put(
        "/users/me/profile",
        headers=h1,
        json={"open_to": "mentoring", "headline": "Staff FastAPI Mentor"},
    )
    await client.post(
        "/posts/",
        headers=h1,
        data={
            "title": "Office Hours for Backend Devs",
            "content": "Happy to review FastAPI architecture PRs.",
            "hashtags": "#Mentorship #FastAPI",
            "post_type": "opportunity",
        },
    )

    people = await client.get(
        "/explore/people?open_to=mentoring&skill=FastAPI", headers=h2
    )
    assert people.status_code == 200
    assert len(people.json()["people"]) == 1
    assert people.json()["people"][0]["username"] == "mentor_dev"

    feed = await client.get("/posts/?author_open_to=mentoring", headers=h2)
    assert feed.status_code == 200
    assert len(feed.json()["data"]) == 1
    assert feed.json()["data"][0]["title"] == "Office Hours for Backend Devs"


@pytest.mark.asyncio
async def test_android_display_label_open_to_normalization_on_signup_and_filter(client):
    # Matches exact payload values sent by the Android APK's OpenToOptions
    s1 = await client.post(
        "/auth/signup",
        json={
            "username": "  apk_builder  ",
            "name": "APK Builder",
            "email": "apkbuilder@example.com",
            "password": "password123",
            "open_to": "Collaborating",
            "preferred_hashtags": ["android", "fastapi"],
            "skills": ["Kotlin"],
        },
    )
    assert s1.status_code == 201
    u1 = s1.json()
    assert u1["user"]["username"] == "apk_builder"
    assert u1["user"]["open_to"] == "collaborating"

    s2 = await client.post(
        "/auth/signup",
        json={
            "username": "work_seeker",
            "name": "Work Seeker",
            "email": "workseeker@example.com",
            "password": "password123",
            "open_to": "Open to work",
        },
    )
    assert s2.status_code == 201
    assert s2.json()["user"]["open_to"] == "open_to_work"

    h1 = auth_headers(u1["access_token"])
    h2 = auth_headers(s2.json()["access_token"])

    # Profile update accepts display label and empty string (cleared toggle)
    fb_upd = await client.put("/users/me/profile", headers=h1, json={"open_to": "Feedback"})
    assert fb_upd.status_code == 200
    assert fb_upd.json()["user"]["open_to"] == "feedback"

    clear_upd = await client.put("/users/me/profile", headers=h1, json={"open_to": ""})
    assert clear_upd.status_code == 200
    assert clear_upd.json()["user"]["open_to"] is None

    # Explore filter matches using Android display label
    people = await client.get("/explore/people?open_to=Open+to+work", headers=h1)
    assert people.status_code == 200
    assert [p["username"] for p in people.json()["people"]] == ["work_seeker"]

    # Author feed filter matches using display label
    await client.post(
        "/posts/",
        headers=h2,
        data={"title": "Looking for Kotlin Roles", "content": "Open for mobile roles"},
    )
    feed = await client.get("/posts/?author_open_to=Open+to+work", headers=h1)
    assert feed.status_code == 200
    assert [p["title"] for p in feed.json()["data"]] == ["Looking for Kotlin Roles"]


@pytest.mark.asyncio
async def test_firebase_token_devices_chat_notify_and_push_wiring(client, monkeypatch):
    u1 = (await signup_user(client, "chat_alice", "chatalice@example.com")).json()
    u2 = (await signup_user(client, "chat_bob", "chatbob@example.com")).json()
    h1 = auth_headers(u1["access_token"])
    h2 = auth_headers(u2["access_token"])

    # Unconfigured Firebase returns 503
    fb_unconf = await client.post("/auth/firebase-token", headers=h1)
    assert fb_unconf.status_code == 503

    # Mock Firebase token minting
    monkeypatch.setattr(firebase_events, "is_firebase_configured", lambda: True)
    monkeypatch.setattr(
        firebase_events,
        "create_firebase_custom_token",
        lambda user_id, extra_claims=None: f"fb_custom_token_{user_id}",
    )
    fb_ok = await client.post("/auth/firebase-token", headers=h1)
    assert fb_ok.status_code == 200
    assert fb_ok.json()["firebase_token"] == f"fb_custom_token_{u1['user']['id']}"
    assert fb_ok.json()["uid"] == str(u1["user"]["id"])

    # Device token register, list, remove
    reg = await client.post(
        "/users/me/devices",
        headers=h2,
        json={"token": "fcm_bob_android_token_12345", "platform": "android"},
    )
    assert reg.status_code == 200
    dev_list = await client.get("/users/me/devices", headers=h2)
    assert len(dev_list.json()["devices"]) == 1

    # Capture push dispatch calls from chat notify, follow, like, comment
    dispatched: list[dict] = []

    async def fake_dispatch(
        recipient_id, tokens, title, body, event_type, data=None
    ):
        dispatched.append(
            {
                "recipient_id": recipient_id,
                "tokens": tokens,
                "title": title,
                "body": body,
                "event_type": event_type,
                "data": data,
            }
        )

    monkeypatch.setattr(firebase_events, "dispatch_push_and_firestore_event", fake_dispatch)
    monkeypatch.setattr(users_router, "dispatch_push_and_firestore_event", fake_dispatch)
    monkeypatch.setattr(posts_router, "dispatch_push_and_firestore_event", fake_dispatch)

    # Chat notify reaches Bob's registered device token
    chat_res = await client.post(
        "/chat/notify",
        headers=h1,
        json={
            "recipient_id": u2["user"]["id"],
            "conversation_id": "1_2",
            "message_preview": "Hey Bob, saw your FastAPI showcase!",
        },
    )
    assert chat_res.status_code == 200
    assert chat_res.json()["tokens_targeted"] == 1
    assert any(d["event_type"] == "chat_message" for d in dispatched)

    # Follow Bob -> Bob appears in chat contacts + push queued
    await client.post(f"/users/{u2['user']['id']}/follow", headers=h1)
    contacts = await client.get("/chat/contacts", headers=h1)
    assert contacts.status_code == 200
    assert any(c["username"] == "chat_bob" for c in contacts.json()["contacts"])
    assert any(d["event_type"] == "new_follower" for d in dispatched)

    # Blocking prevents chat notify
    await client.post(f"/users/{u1['user']['id']}/block", headers=h2)
    blocked_chat = await client.post(
        "/chat/notify",
        headers=h1,
        json={
            "recipient_id": u2["user"]["id"],
            "conversation_id": "1_2",
            "message_preview": "Blocked check",
        },
    )
    assert blocked_chat.status_code == 403

    # Unregister device token
    del_dev = await client.delete(
        "/users/me/devices?token=fcm_bob_android_token_12345", headers=h2
    )
    assert del_dev.status_code == 200
    assert len((await client.get("/users/me/devices", headers=h2)).json()["devices"]) == 0


def test_firebase_service_parsing_and_multicast_dead_token_detection(monkeypatch):
    import base64
    import json
    from types import SimpleNamespace

    from app.core import firebase_service

    sample = {"project_id": "demo-proj", "type": "service_account"}
    assert firebase_service._parse_service_account_payload(json.dumps(sample)) == sample
    encoded = base64.b64encode(json.dumps(sample).encode("utf-8")).decode("utf-8")
    assert firebase_service._parse_service_account_payload(encoded) == sample

    monkeypatch.setattr(firebase_service, "get_firebase_app", lambda: object())

    class FakeResp:
        responses = [
            SimpleNamespace(success=True, exception=None),
            SimpleNamespace(
                success=False,
                exception=RuntimeError("Requested entity was not found (UNREGISTERED)"),
            ),
        ]

    monkeypatch.setattr(
        firebase_service.messaging,
        "send_each",
        lambda messages, app=None: FakeResp(),
    )
    dead = firebase_service.send_fcm_multicast(
        tokens=["good_tok", "stale_tok"],
        title="Hi",
        body="Test",
        data={"type": "chat"},
    )
    assert dead == ["stale_tok"]


def test_cloudinary_url_parsing_supports_standard_and_single_slash():
    from app.core.config import Settings

    s1 = Settings(CLOUDINARY_URL="cloudinary://12345:secret99@mycloud")
    assert s1.CLOUDINARY_API_KEY == "12345"
    assert s1.CLOUDINARY_API_SECRET == "secret99"
    assert s1.CLOUDINARY_CLOUD_NAME == "mycloud"

    s2 = Settings(CLOUDINARY_URL="cloudinary:/12345:secret99@mycloud")
    assert s2.CLOUDINARY_API_KEY == "12345"
    assert s2.CLOUDINARY_API_SECRET == "secret99"
    assert s2.CLOUDINARY_CLOUD_NAME == "mycloud"

    s3 = Settings(
        CLOUDINARY_CLOUD_NAME="  mycloud  ",
        CLOUDINARY_API_KEY=" '12345' ",
        CLOUDINARY_API_SECRET=' "secret99" ',
    )
    assert s3.CLOUDINARY_CLOUD_NAME == "mycloud"
    assert s3.CLOUDINARY_API_KEY == "12345"
    assert s3.CLOUDINARY_API_SECRET == "secret99"


def test_firebase_service_long_base64_payload_avoids_enametoolong():
    import base64
    import json

    from app.core import firebase_service

    long_sample = {
        "type": "service_account",
        "project_id": "blogin-e6f42",
        "private_key": "x" * 600,
    }
    encoded = base64.b64encode(json.dumps(long_sample).encode("utf-8")).decode("utf-8")
    assert len(encoded) > 255
    assert firebase_service._parse_service_account_payload(encoded) == long_sample


@pytest.mark.asyncio
async def test_cloudinary_502_surfaces_safe_error_message(client, monkeypatch):
    import httpx
    from app.core.config import settings

    u = (await signup_user(client, "err502", "err502@example.com")).json()
    h = auth_headers(u["access_token"])

    monkeypatch.setattr(settings, "CLOUDINARY_CLOUD_NAME", "demo")
    monkeypatch.setattr(settings, "CLOUDINARY_API_KEY", "test_key_123")
    monkeypatch.setattr(settings, "CLOUDINARY_API_SECRET", "super_secret_xyz")

    class FakeErrResponse:
        status_code = 401
        text = '{"error":{"message":"Invalid Signature with super_secret_xyz"}}'

        def json(self):
            return {"error": {"message": "Invalid Signature with super_secret_xyz"}}

    orig_post = httpx.AsyncClient.post

    async def fake_post(self, url, *args, **kwargs):
        if "cloudinary.com" in str(url):
            return FakeErrResponse()
        return await orig_post(self, url, *args, **kwargs)

    monkeypatch.setattr(httpx.AsyncClient, "post", fake_post)

    res = await client.post(
        "/media/upload?folder=posts",
        headers=h,
        files={"file": ("shot.png", b"\x89PNG\r\n\x1a\n", "image/png")},
    )
    assert res.status_code == 502
    detail = res.json()["detail"]
    assert "Cloudinary HTTP 401" in detail
    assert "super_secret_xyz" not in detail
