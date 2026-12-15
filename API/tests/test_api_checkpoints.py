import json
from pathlib import Path

import pytest

from app.core.config import settings
from app.core.storage import chunk_file_path, resolve_upload_dir
from app.routers import firebase_events
from tests.test_api_phase1 import auth_headers, signup_user


@pytest.mark.asyncio
async def test_multi_attachment_batch_and_post_creation(client):
    u = (await signup_user(client, "multi_user", "multi@example.com")).json()
    h = auth_headers(u["access_token"])

    png_bytes = b"\x89PNG\r\n\x1a\n\x00\x00\x00\rIHDR"
    pdf_bytes = b"%PDF-1.4\n1 0 obj\n<<>>\nendobj\n"
    md_bytes = b"# Architecture Notes\nHello\n"

    # Batch upload 3 different file types at once
    batch_res = await client.post(
        "/media/upload-batch?folder=posts",
        headers=h,
        files=[
            ("files", ("arch.png", png_bytes, "image/png")),
            ("files", ("spec.pdf", pdf_bytes, "application/pdf")),
            ("files", ("notes.md", md_bytes, "text/markdown")),
        ],
    )
    assert batch_res.status_code == 201
    batch = batch_res.json()
    assert batch["count"] == 3
    assert [a["type"] for a in batch["attachments"]] == [
        "image",
        "document",
        "document",
    ]

    # Reject > 10 files in a batch
    too_many = await client.post(
        "/media/upload-batch",
        headers=h,
        files=[("files", (f"f{i}.png", png_bytes, "image/png")) for i in range(11)],
    )
    assert too_many.status_code == 400

    # Create post directly with multiple files in one multipart call
    post_res = await client.post(
        "/posts/",
        headers=h,
        data={
            "title": "System Design Deck",
            "content": "Attaching architecture PNG and PDF spec.",
            "hashtags": "#Architecture #FastAPI",
            "post_type": "showcase",
        },
        files=[
            ("files", ("diagram.png", png_bytes, "image/png")),
            ("files", ("deck.pdf", pdf_bytes, "application/pdf")),
        ],
    )
    assert post_res.status_code == 201
    post = post_res.json()
    assert len(post["attachments"]) == 2
    assert post["image_url"] == post["attachments"][0]["url"]
    assert post["attachments"][1]["type"] == "document"

    # Create post using pre-uploaded attachments_json (e.g. from resumable / batch upload)
    pre_res = await client.post(
        "/posts/",
        headers=h,
        data={
            "title": "Pre-uploaded Attachments Post",
            "content": "Links already uploaded files.",
            "attachments_json": json.dumps(batch["attachments"]),
        },
    )
    assert pre_res.status_code == 201
    assert len(pre_res.json()["attachments"]) == 3

    # Update post attachments via attachments_json
    upd_res = await client.put(
        f"/posts/{post['id']}",
        headers=h,
        data={"attachments_json": json.dumps([batch["attachments"][1]])},
    )
    assert upd_res.status_code == 200
    assert len(upd_res.json()["attachments"]) == 1
    assert upd_res.json()["image_url"] is None


@pytest.mark.asyncio
async def test_resumable_chunked_upload_and_cloudinary_auto_signature(client, monkeypatch):
    u = (await signup_user(client, "resume_user", "resume@example.com")).json()
    h = auth_headers(u["access_token"])

    chunk1 = b"A" * 500
    chunk2 = b"B" * 700
    full_payload = chunk1 + chunk2

    init_res = await client.post(
        "/media/uploads/init",
        headers=h,
        json={
            "filename": "architecture_guide.pdf",
            "mime_type": "application/pdf",
            "total_size": len(full_payload),
            "folder": "posts",
        },
    )
    assert init_res.status_code == 201
    session_id = init_res.json()["session_id"]

    # Upload first chunk at offset 0
    p1 = await client.patch(
        f"/media/uploads/{session_id}?offset=0",
        headers=h,
        files={"chunk": ("part1", chunk1, "application/octet-stream")},
    )
    assert p1.status_code == 200
    assert p1.json()["uploaded_bytes"] == 500
    assert p1.json()["remaining_bytes"] == 700

    # Simulate resume query after network drop
    status_res = await client.get(f"/media/uploads/{session_id}", headers=h)
    assert status_res.status_code == 200
    assert status_res.json()["uploaded_bytes"] == 500

    # Retrying wrong offset yields 409 with X-Uploaded-Bytes header
    conflict = await client.patch(
        f"/media/uploads/{session_id}?offset=0",
        headers=h,
        files={"chunk": ("part1", chunk1, "application/octet-stream")},
    )
    assert conflict.status_code == 409
    assert conflict.headers["X-Uploaded-Bytes"] == "500"

    # Resume using Upload-Offset header for second chunk
    p2 = await client.patch(
        f"/media/uploads/{session_id}",
        headers={**h, "Upload-Offset": "500"},
        files={"chunk": ("part2", chunk2, "application/octet-stream")},
    )
    assert p2.status_code == 200
    assert p2.json()["uploaded_bytes"] == 1200
    assert p2.json()["remaining_bytes"] == 0

    # Complete upload & verify exact assembled bytes on disk
    comp_res = await client.post(f"/media/uploads/{session_id}/complete", headers=h)
    assert comp_res.status_code == 200
    comp_data = comp_res.json()
    assert comp_data["attachment"]["type"] == "document"
    assert comp_data["attachment"]["size"] == 1200

    saved_name = Path(comp_data["url"]).name
    saved_file = resolve_upload_dir() / saved_name
    assert saved_file.read_bytes() == full_payload
    assert not chunk_file_path(session_id).exists()

    # Idempotent complete call returns same URL
    comp_again = await client.post(f"/media/uploads/{session_id}/complete", headers=h)
    assert comp_again.status_code == 200
    assert comp_again.json()["url"] == comp_data["url"]

    # Abort flow cleans up partial file
    init2 = await client.post(
        "/media/uploads/init",
        headers=h,
        json={
            "filename": "clip.mp4",
            "mime_type": "video/mp4",
            "total_size": 1024,
            "folder": "chat",
        },
    )
    sid2 = init2.json()["session_id"]
    assert chunk_file_path(sid2).exists()
    abort_res = await client.delete(f"/media/uploads/{sid2}", headers=h)
    assert abort_res.status_code == 200
    assert not chunk_file_path(sid2).exists()

    # Cloudinary auto resource_type signature
    monkeypatch.setattr(settings, "CLOUDINARY_CLOUD_NAME", "demo")
    monkeypatch.setattr(settings, "CLOUDINARY_API_KEY", "key")
    monkeypatch.setattr(settings, "CLOUDINARY_API_SECRET", "sec")
    sig = await client.post(
        "/media/cloudinary-signature?folder=chat&resource_type=auto", headers=h
    )
    assert sig.status_code == 200
    assert sig.json()["upload_url"].endswith("/auto/upload")
    assert sig.json()["supports_chunked_resumable"] is True


@pytest.mark.asyncio
async def test_comment_edit_delete_and_chat_delete_sync(client, monkeypatch):
    owner = (await signup_user(client, "post_owner", "owner@example.com")).json()
    commenter = (await signup_user(client, "commenter", "commenter@example.com")).json()
    outsider = (await signup_user(client, "outsider", "outsider@example.com")).json()

    h_owner = auth_headers(owner["access_token"])
    h_comm = auth_headers(commenter["access_token"])
    h_out = auth_headers(outsider["access_token"])

    post = (
        await client.post(
            "/posts/",
            headers=h_owner,
            data={"title": "Comment Test", "content": "Testing edit and delete"},
        )
    ).json()
    post_id = post["id"]

    # Commenter adds root comment, owner adds nested reply
    c_root = (
        await client.post(
            f"/posts/{post_id}/comments",
            headers=h_comm,
            json={"content": "Original comment"},
        )
    ).json()
    c_reply = (
        await client.post(
            f"/posts/{post_id}/comments",
            headers=h_owner,
            json={"content": "Reply to comment", "parent_id": c_root["id"]},
        )
    ).json()
    assert c_reply["parent_id"] == c_root["id"]

    # Outsider cannot edit or delete commenter's comment
    assert (
        await client.put(
            f"/posts/{post_id}/comments/{c_root['id']}",
            headers=h_out,
            json={"content": "Tamper"},
        )
    ).status_code == 403
    assert (
        await client.delete(
            f"/posts/{post_id}/comments/{c_root['id']}", headers=h_out
        )
    ).status_code == 403

    # Commenter edits own comment
    edited = await client.put(
        f"/posts/{post_id}/comments/{c_root['id']}",
        headers=h_comm,
        json={"content": "Updated comment"},
    )
    assert edited.status_code == 200
    assert edited.json()["content"] == "Updated comment"

    # Deleting root comment removes root + nested reply and updates comments_count to 0
    del_res = await client.delete(
        f"/posts/{post_id}/comments/{c_root['id']}", headers=h_comm
    )
    assert del_res.status_code == 200
    assert del_res.json()["deleted_count"] == 2
    assert del_res.json()["comments_count"] == 0

    post_after = (await client.get(f"/posts/{post_id}", headers=h_owner)).json()
    assert post_after["comments_count"] == 0
    assert (
        await client.get(f"/posts/{post_id}/comments", headers=h_owner)
    ).json() == []

    # Chat message delete sync endpoint
    events: list[dict] = []

    async def fake_dispatch(recipient_id, tokens, title, body, event_type, data=None):
        events.append({"recipient_id": recipient_id, "event_type": event_type, "data": data})

    monkeypatch.setattr(firebase_events, "dispatch_push_and_firestore_event", fake_dispatch)
    sync_res = await client.post(
        "/chat/message-deleted",
        headers=h_owner,
        json={
            "recipient_id": commenter["user"]["id"],
            "conversation_id": "1_2",
            "message_id": "msg_99",
        },
    )
    assert sync_res.status_code == 200
    assert events[0]["event_type"] == "chat_message_deleted"
    assert events[0]["data"]["message_id"] == "msg_99"


@pytest.mark.asyncio
async def test_android_json_post_update_and_raw_binary_chunk_upload(client):
    user = (await signup_user(client, "android_dev", "android@example.com")).json()
    h = auth_headers(user["access_token"])

    # Update preferred hashtags includes non-breaking `message` for MessageResponseDto
    tag_res = await client.put(
        "/users/me/hashtags",
        headers=h,
        json={"hashtags": ["Kotlin", "#Compose"]},
    )
    assert tag_res.status_code == 200
    assert "message" in tag_res.json()
    assert tag_res.json()["preferred_hashtags"] == ["#Kotlin", "#Compose"]

    # Raw binary resumable upload (Android OkHttp `@Body RequestBody`)
    part1 = b"0123456789" * 30
    part2 = b"abcdefghij" * 20
    full_bin = part1 + part2

    init_res = await client.post(
        "/media/uploads/init",
        headers=h,
        json={
            "filename": "design_spec.pdf",
            "mime_type": "application/octet-stream",
            "total_size": len(full_bin),
            "folder": "posts",
        },
    )
    assert init_res.status_code == 201
    sid = init_res.json()["session_id"]

    p1 = await client.patch(
        f"/media/uploads/{sid}?offset=0",
        headers={**h, "Content-Type": "application/octet-stream"},
        content=part1,
    )
    assert p1.status_code == 200
    assert p1.json()["uploaded_bytes"] == len(part1)

    p2 = await client.patch(
        f"/media/uploads/{sid}?offset={len(part1)}",
        headers={**h, "Content-Type": "application/octet-stream"},
        content=part2,
    )
    assert p2.status_code == 200
    assert p2.json()["uploaded_bytes"] == len(full_bin)

    comp = await client.post(f"/media/uploads/{sid}/complete", headers=h)
    assert comp.status_code == 200
    saved_file = resolve_upload_dir() / Path(comp.json()["url"]).name
    assert saved_file.read_bytes() == full_bin

    # Create a post via multipart, then update it via JSON (Android `PostUpdateRequestDto`)
    created = (
        await client.post(
            "/posts/",
            headers=h,
            data={"title": "Initial Title", "content": "Initial Content"},
        )
    ).json()
    post_id = created["id"]

    json_upd = await client.put(
        f"/posts/{post_id}",
        headers=h,
        json={
            "title": "Updated via JSON",
            "content": "Kotlin + Compose client update",
            "hashtags": "#Kotlin #FastAPI",
            "post_type": "showcase",
            "visibility": "public",
            "published": False,
        },
    )
    assert json_upd.status_code == 200
    body = json_upd.json()
    assert body["title"] == "Updated via JSON"
    assert body["post_type"] == "showcase"
    assert body["published"] is False

    # Trailing slash variant + attachments JSON array also works
    json_upd_slash = await client.put(
        f"/posts/{post_id}/",
        headers=h,
        json={
            "published": True,
            "attachments": [comp.json()["attachment"]],
        },
    )
    assert json_upd_slash.status_code == 200
    assert json_upd_slash.json()["published"] is True
    assert len(json_upd_slash.json()["attachments"]) == 1


@pytest.mark.asyncio
async def test_direct_to_storage_sign_confirm_and_avatar_url(client, monkeypatch):
    from app.core.config import settings

    u = (await signup_user(client, "direct_up", "direct@example.com")).json()
    h = auth_headers(u["access_token"])

    # Unconfigured cloud storage returns 503 so clients know to use local fallback only in dev
    unconf = await client.post(
        "/media/sign",
        headers=h,
        json={"filename": "clip.mp4", "mime_type": "video/mp4", "folder": "posts"},
    )
    assert unconf.status_code == 503

    # Cloudinary mode: validate format/size & issue signed target (~1KB JSON)
    monkeypatch.setattr(settings, "CLOUDINARY_CLOUD_NAME", "demo")
    monkeypatch.setattr(settings, "CLOUDINARY_API_KEY", "key_1")
    monkeypatch.setattr(settings, "CLOUDINARY_API_SECRET", "sec_1")

    bad_avatar = await client.post(
        "/media/sign",
        headers=h,
        json={"filename": "doc.pdf", "mime_type": "application/pdf", "folder": "avatars"},
    )
    assert bad_avatar.status_code == 400

    too_big = await client.post(
        "/media/sign",
        headers=h,
        json={
            "filename": "huge.mp4",
            "mime_type": "video/mp4",
            "folder": "posts",
            "total_size": 999 * 1024 * 1024,
        },
    )
    assert too_big.status_code == 413

    sign_res = await client.post(
        "/media/sign",
        headers=h,
        json={
            "filename": "spec.pdf",
            "mime_type": "application/pdf",
            "folder": "chat",
            "total_size": 204800,
        },
    )
    assert sign_res.status_code == 200
    sdata = sign_res.json()
    assert sdata["provider"] == "cloudinary"
    assert sdata["method"] == "POST"
    assert sdata["resource_type"] == "raw"
    assert sdata["attachment_type"] == "document"
    assert sdata["fields"]["folder"] == "blogram/chat"
    assert sdata["session_id"]

    # Confirm direct upload URL records completed session & validates cloud host
    bad_url = await client.post(
        "/media/confirm",
        headers=h,
        json={
            "url": "https://res.cloudinary.com/other_cloud/raw/upload/v1/x.pdf",
            "filename": "spec.pdf",
            "mime_type": "application/pdf",
            "folder": "chat",
            "size": 204800,
            "session_id": sdata["session_id"],
        },
    )
    assert bad_url.status_code == 400

    conf_res = await client.post(
        "/media/confirm",
        headers=h,
        json={
            "url": "https://res.cloudinary.com/demo/raw/upload/v1/blogram/chat/spec.pdf",
            "filename": "spec.pdf",
            "mime_type": "application/pdf",
            "folder": "chat",
            "size": 204800,
            "session_id": sdata["session_id"],
        },
    )
    assert conf_res.status_code == 201
    cdata = conf_res.json()
    assert cdata["attachment"]["type"] == "document"
    assert cdata["attachment"]["size"] == 204800

    status_res = await client.get(f"/media/uploads/{sdata['session_id']}", headers=h)
    assert status_res.status_code == 200
    assert status_res.json()["status"] == "completed"
    assert status_res.json()["final_url"] == cdata["url"]

    # Direct avatar URL JSON registration via POST /users/me/avatar
    avatar_res = await client.post(
        "/users/me/avatar",
        headers=h,
        json={"url": "https://res.cloudinary.com/demo/image/upload/v1/blogram/avatars/a.jpg"},
    )
    assert avatar_res.status_code == 200
    assert avatar_res.json()["profile_pic"].endswith("/avatars/a.jpg")
    assert avatar_res.json()["user"]["profile_pic"].endswith("/avatars/a.jpg")

    # S3 / Cloudflare R2 SigV4 presigned PUT URL mode
    monkeypatch.setattr(settings, "S3_ENDPOINT_URL", "https://acct.r2.cloudflarestorage.com")
    monkeypatch.setattr(settings, "S3_REGION", "auto")
    monkeypatch.setattr(settings, "S3_BUCKET", "blogin-media")
    monkeypatch.setattr(settings, "S3_ACCESS_KEY_ID", "AKIA_TEST")
    monkeypatch.setattr(settings, "S3_SECRET_ACCESS_KEY", "SECRET_TEST")
    monkeypatch.setattr(settings, "S3_PUBLIC_BASE_URL", "https://cdn.blogin.dev")

    r2_sign = await client.post(
        "/media/sign",
        headers=h,
        json={"filename": "shot.png", "mime_type": "image/png", "folder": "posts", "total_size": 1024},
    )
    assert r2_sign.status_code == 200
    rdata = r2_sign.json()
    assert rdata["provider"] == "s3_presigned"
    assert rdata["method"] == "PUT"
    assert "X-Amz-Signature=" in rdata["upload_url"]
    assert rdata["public_url"].startswith("https://cdn.blogin.dev/blogram/posts/")
    assert rdata["public_url"].endswith(".png")

    r2_conf = await client.post(
        "/media/confirm",
        headers=h,
        json={
            "url": rdata["public_url"],
            "filename": "shot.png",
            "mime_type": "image/png",
            "folder": "posts",
            "size": 1024,
            "session_id": rdata["session_id"],
            "storage": "s3_presigned",
        },
    )
    assert r2_conf.status_code == 201
    assert r2_conf.json()["url"] == rdata["public_url"]

    # Backwards-compatible Android `#5` confirm payload (`name` alias, omitted `session_id`, extensionless image filename)
    monkeypatch.setattr(settings, "S3_ENDPOINT_URL", "")
    monkeypatch.setattr(settings, "S3_BUCKET", "")
    noext_sign = await client.post(
        "/media/sign",
        headers=h,
        json={"filename": "1000012345", "mime_type": "image/jpeg", "folder": "avatars", "total_size": 4096},
    )
    assert noext_sign.status_code == 200
    assert noext_sign.json()["attachment_type"] == "image"

    alias_conf = await client.post(
        "/media/confirm",
        headers=h,
        json={
            "url": "https://res.cloudinary.com/demo/image/upload/v1/blogram/avatars/avatar.jpg",
            "type": "image",
            "name": "1000012345",
            "mime_type": "image/jpeg",
            "size": 4096,
            "folder": "avatars",
            "provider": "cloudinary",
        },
    )
    assert alias_conf.status_code == 201
    assert alias_conf.json()["session_id"] == noext_sign.json()["session_id"]
    assert alias_conf.json()["attachment"]["name"] == "1000012345"
    assert alias_conf.json()["attachment"]["type"] == "image"


@pytest.mark.asyncio
async def test_shareable_post_link_og_page_and_server_admin_flag(client):
    admin = (
        await signup_user(
            client,
            "himanshu_admin",
            "himanshug092003@gmail.com",
            name="Himanshu Admin",
        )
    ).json()
    normal = (
        await signup_user(
            client,
            "regular_dev",
            "regular@example.com",
            name="Regular Dev",
        )
    ).json()

    assert admin["user"]["is_server_admin"] is True
    assert normal["user"]["is_server_admin"] is False

    h_admin = auth_headers(admin["access_token"])
    h_norm = auth_headers(normal["access_token"])

    me_admin = (await client.get("/users/me", headers=h_admin)).json()
    me_norm = (await client.get("/users/me", headers=h_norm)).json()
    assert me_admin["is_server_admin"] is True
    assert me_norm["is_server_admin"] is False

    public_prof = (await client.get("/users/himanshu_admin/profile", headers=h_norm)).json()
    assert "is_server_admin" not in public_prof

    # Create public post with XSS chars + attachment and generate shareable link
    pub_post = (
        await client.post(
            "/posts/",
            headers=h_norm,
            data={
                "title": "Kotlin <Compose> Deep Dive",
                "content": "Pinch to zoom & media lightbox guide",
                "hashtags": "#Kotlin #Compose",
                "attachments_json": json.dumps(
                    [
                        {
                            "url": "https://res.cloudinary.com/demo/image/upload/v1/shot.png",
                            "type": "image",
                            "name": "shot.png",
                            "mime_type": "image/png",
                            "size": 1234,
                        }
                    ]
                ),
            },
        )
    ).json()
    pid = pub_post["id"]
    assert pub_post["share_url"].endswith(f"/p/{pid}")

    share_res = await client.post(f"/posts/{pid}/share")
    assert share_res.status_code == 200
    sdata = share_res.json()
    assert sdata["post_id"] == pid
    assert sdata["share_url"].endswith(f"/p/{pid}")
    assert sdata["deep_link"] == f"blogin://post/{pid}"
    assert sdata["share_url"] in sdata["share_text"]

    # Public OG landing page escapes script tags & exposes og:image
    html_res = await client.get(f"/p/{pid}")
    assert html_res.status_code == 200
    assert "&lt;Compose&gt;" in html_res.text
    assert 'property="og:image"' in html_res.text
    assert f'href="blogin://post/{pid}"' in html_res.text

    # Followers-only post is blocked on public /p/{id} and unauthenticated share endpoint
    priv_post = (
        await client.post(
            "/posts/",
            headers=h_norm,
            data={
                "title": "Secret Draft",
                "content": "Followers only secret",
                "visibility": "followers",
            },
        )
    ).json()
    priv_id = priv_post["id"]
    assert (await client.post(f"/posts/{priv_id}/share")).status_code == 403
    priv_html = await client.get(f"/p/{priv_id}")
    assert priv_html.status_code == 403
    assert "Secret Draft" not in priv_html.text


@pytest.mark.asyncio
async def test_dm_attachment_delete_media_destroy_and_reactions(client, monkeypatch):
    from app.routers import firebase_events

    alice = (await signup_user(client, "dm_alice", "dmalice@example.com")).json()
    bob = (await signup_user(client, "dm_bob", "dmbob@example.com")).json()
    h_alice = auth_headers(alice["access_token"])
    h_bob = auth_headers(bob["access_token"])

    # Local upload -> confirm -> test ownership & POST /media/delete + POST /chat/attachment-deleted
    up = await client.post(
        "/media/upload?folder=chat",
        headers=h_alice,
        files={"file": ("voice.m4a", b"M4ADATA123", "audio/mp4")},
    )
    assert up.status_code == 201
    up_url = up.json()["url"]

    conf = await client.post(
        "/media/confirm",
        headers=h_alice,
        json={
            "url": up_url,
            "filename": "voice.m4a",
            "mime_type": "audio/mp4",
            "folder": "chat",
            "size": 10,
        },
    )
    assert conf.status_code == 201
    sid = conf.json()["session_id"]
    saved_path = resolve_upload_dir() / Path(up_url).name
    assert saved_path.exists()

    # Bob cannot delete Alice's attachment
    forb = await client.post(
        "/chat/attachment-deleted",
        headers=h_bob,
        json={
            "recipient_id": alice["user"]["id"],
            "conversation_id": "1_2",
            "message_id": "m1",
            "attachment_url": up_url,
            "remaining_count": 0,
        },
    )
    assert forb.status_code == 403
    assert (await client.post("/media/delete", headers=h_bob, json={"url": up_url})).status_code == 403

    events: list[dict] = []

    async def fake_dispatch(recipient_id, tokens, title, body, event_type, data=None):
        events.append({"recipient_id": recipient_id, "body": body, "event_type": event_type, "data": data})

    monkeypatch.setattr(firebase_events, "dispatch_push_and_firestore_event", fake_dispatch)

    # Alice removes the DM attachment -> deletes local file, marks session deleted, queues sync
    del_att = await client.post(
        "/chat/attachment-deleted",
        headers=h_alice,
        json={
            "recipient_id": bob["user"]["id"],
            "conversation_id": "1_2",
            "message_id": "m1",
            "attachment_url": up_url,
            "remaining_count": 1,
        },
    )
    assert del_att.status_code == 200
    assert del_att.json()["deleted"] is True
    assert not saved_path.exists()
    assert (await client.get(f"/media/uploads/{sid}", headers=h_alice)).json()["status"] == "deleted"
    assert events[-1]["event_type"] == "chat_attachment_deleted"
    assert events[-1]["data"]["remaining_count"] == "1"

    # Android-style `text` payload on /chat/notify also works
    notify_res = await client.post(
        "/chat/notify",
        headers=h_alice,
        json={
            "recipient_id": bob["user"]["id"],
            "conversation_id": "1_2",
            "text": "Check this photo!",
            "sender_name": "Alice",
        },
    )
    assert notify_res.status_code == 200
    assert events[-1]["event_type"] == "chat_message"

    # WhatsApp-style DM reactions
    await client.post(
        "/users/me/devices",
        headers=h_bob,
        json={"token": "bob_device_token_123456", "platform": "android"},
    )
    react_res = await client.post(
        "/chat/react",
        headers=h_alice,
        json={
            "recipient_id": bob["user"]["id"],
            "conversation_id": "1_2",
            "message_id": "m2",
            "emoji": "❤️",
            "message_preview": "Shipped the build!",
        },
    )
    assert react_res.status_code == 200
    assert react_res.json()["tokens_targeted"] == 1
    assert events[-1]["event_type"] == "chat_reaction"
    assert events[-1]["data"]["emoji"] == "❤️"
    assert "Reacted ❤️" in events[-1]["body"]

    # Multi-codepoint ZWJ emoji reaction from keyboard also succeeds cleanly
    zwj_res = await client.post(
        "/chat/react",
        headers=h_alice,
        json={
            "recipient_id": bob["user"]["id"],
            "conversation_id": "1_2",
            "message_id": "m2",
            "emoji": "👨‍👩‍👧‍👦",
            "message_preview": "Shipped the build!",
        },
    )
    assert zwj_res.status_code == 200
    assert events[-1]["data"]["emoji"] == "👨‍👩‍👧‍👦"

    # Clearing a reaction succeeds silently without pushing
    prev_len = len(events)
    clear_res = await client.post(
        "/chat/react",
        headers=h_alice,
        json={
            "recipient_id": bob["user"]["id"],
            "conversation_id": "1_2",
            "message_id": "m2",
            "emoji": None,
        },
    )
    assert clear_res.status_code == 200
    assert len(events) == prev_len
