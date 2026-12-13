import pytest


async def signup_user(
    client,
    username: str,
    email: str,
    password: str = "Password123!",
    name: str | None = None,
    is_private: bool = False,
    preferred_hashtags: list[str] | None = None,
    headline: str | None = None,
    skills: list[str] | None = None,
):
    payload = {
        "username": username,
        "name": name or username.title(),
        "email": email,
        "password": password,
        "is_private": is_private,
        "preferred_hashtags": preferred_hashtags or ["#FastAPI", "#Coding"],
        "headline": headline,
        "skills": skills or ["Python", "FastAPI"],
    }
    return await client.post("/auth/signup", json=payload)


def auth_headers(token: str) -> dict[str, str]:
    return {"Authorization": f"Bearer {token}"}


@pytest.mark.asyncio
async def test_health_and_root(client):
    root_res = await client.get("/")
    assert root_res.status_code == 200
    assert root_res.json()["status"] == "ok"

    health_res = await client.get("/health")
    assert health_res.status_code == 200
    assert health_res.json()["status"] == "ok"


@pytest.mark.asyncio
async def test_auth_signup_login_json_form_and_refresh(client):
    res = await signup_user(
        client,
        username="Arjun_Dev",
        email="Arjun@Example.com",
        headline="Backend Engineer",
        preferred_hashtags=["#Krishna", "FastAPI"],
    )
    assert res.status_code == 201
    data = res.json()
    assert data["access_token"]
    assert data["refresh_token"]
    assert data["user"]["username"] == "arjun_dev"
    assert data["user"]["email"] == "arjun@example.com"
    assert "hashed_password" not in data["user"]
    assert data["user"]["preferred_hashtags"] == ["#Krishna", "#FastAPI"]

    # Duplicate username & email rejected
    dup_user = await signup_user(client, username="arjun_dev", email="other@example.com")
    assert dup_user.status_code == 400
    dup_email = await signup_user(client, username="other_user", email="arjun@example.com")
    assert dup_email.status_code == 400

    # JSON login by email (case-insensitive)
    login_json = await client.post(
        "/auth/login",
        json={"username": "ARJUN@EXAMPLE.COM", "password": "Password123!"},
    )
    assert login_json.status_code == 200
    assert login_json.json()["access_token"]
    assert login_json.json()["refresh_token"]

    # OAuth2 form login by username
    login_form = await client.post(
        "/auth/login",
        data={"username": "arjun_dev", "password": "Password123!"},
    )
    assert login_form.status_code == 200
    tokens = login_form.json()

    # Wrong password rejected
    bad_login = await client.post(
        "/auth/login",
        json={"username": "arjun_dev", "password": "wrong"},
    )
    assert bad_login.status_code == 401

    # Refresh rotation works, access token rejected on refresh endpoint
    refresh_res = await client.post(
        "/auth/refresh", json={"refresh_token": tokens["refresh_token"]}
    )
    assert refresh_res.status_code == 200
    assert refresh_res.json()["access_token"]
    assert refresh_res.json()["refresh_token"]

    bad_refresh = await client.post(
        "/refresh", json={"refresh_token": tokens["access_token"]}
    )
    assert bad_refresh.status_code == 401


@pytest.mark.asyncio
async def test_profile_craft_fields_projects_and_hashtags(client):
    signup = await signup_user(client, "priya", "priya@example.com")
    token = signup.json()["access_token"]
    headers = auth_headers(token)

    me_res = await client.get("/users/me", headers=headers)
    assert me_res.status_code == 200
    assert me_res.json()["username"] == "priya"
    assert "hashed_password" not in me_res.json()

    # Update profile with LinkedIn-style craft fields
    upd_res = await client.put(
        "/users/me/profile",
        headers=headers,
        json={
            "headline": "Mobile & AI Systems Builder",
            "location": "Bengaluru, IN",
            "open_to": "collaborating",
            "github_url": "https://github.com/priya",
            "skills": ["React Native", "TypeScript", "FastAPI"],
        },
    )
    assert upd_res.status_code == 200
    assert upd_res.json()["user"]["headline"] == "Mobile & AI Systems Builder"
    assert upd_res.json()["user"]["open_to"] == "collaborating"

    # Update preferred hashtags
    tag_res = await client.put(
        "/users/me/hashtags",
        headers=headers,
        json={"hashtags": ["ReactNative", "#AI", "#Design"]},
    )
    assert tag_res.status_code == 200
    assert tag_res.json()["preferred_hashtags"] == ["#ReactNative", "#AI", "#Design"]

    # Add & delete showcase project
    proj_res = await client.post(
        "/users/me/projects",
        headers=headers,
        json={
            "title": "NichePulse Android",
            "summary": "Real-time niche community mobile app.",
            "tech_tags": ["React Native", "Firebase", "FastAPI"],
            "link_url": "https://github.com/priya/nichepulse",
        },
    )
    assert proj_res.status_code == 201
    proj_id = proj_res.json()["id"]

    # Public profile check (previously broken with User.id == id)
    pub_res = await client.get("/users/priya/profile", headers=headers)
    assert pub_res.status_code == 200
    profile = pub_res.json()
    assert profile["username"] == "priya"
    assert len(profile["projects"]) == 1
    assert profile["projects"][0]["title"] == "NichePulse Android"

    # Search users by headline
    search_res = await client.get("/users/search?query=Mobile", headers=headers)
    assert search_res.status_code == 200
    assert len(search_res.json()["users"]) == 1

    # Register FCM device token
    dev_res = await client.post(
        "/users/me/devices",
        headers=headers,
        json={"token": "fcm_device_token_1234567890", "platform": "android"},
    )
    assert dev_res.status_code == 200

    del_proj = await client.delete(f"/users/me/projects/{proj_id}", headers=headers)
    assert del_proj.status_code == 200


@pytest.mark.asyncio
async def test_private_follow_requests_privacy_gate_and_notifications(client):
    alice = (
        await signup_user(client, "alice_private", "alice@example.com", is_private=True)
    ).json()
    bob = (await signup_user(client, "bob_builder", "bob@example.com")).json()

    alice_h = auth_headers(alice["access_token"])
    bob_h = auth_headers(bob["access_token"])

    # Alice creates a post while private
    alice_post = await client.post(
        "/posts/",
        headers=alice_h,
        data={
            "title": "Private Note",
            "content": "Only followers should see this.",
            "hashtags": "#Architecture",
            "post_type": "insight",
        },
    )
    assert alice_post.status_code == 201
    alice_post_id = alice_post.json()["id"]

    # Bob cannot see Alice's private posts before being accepted
    bob_feed_before = await client.get("/posts/", headers=bob_h)
    assert all(p["id"] != alice_post_id for p in bob_feed_before.json()["data"])

    bob_user_posts_before = await client.get("/users/alice_private/posts", headers=bob_h)
    assert bob_user_posts_before.status_code == 403

    bob_followers_before = await client.get(
        "/users/alice_private/followers", headers=bob_h
    )
    assert bob_followers_before.status_code == 403

    # Bob requests to follow Alice (previously returned early without DB insert!)
    follow_res = await client.post(
        f"/users/{alice['user']['id']}/follow",
        headers=bob_h,
        json={"kind": "connect", "note": "Love your backend architecture posts!"},
    )
    assert follow_res.status_code == 200
    assert follow_res.json()["status"] == "pending"

    # Alice sees incoming follow request & notification
    req_res = await client.get("/users/me/follow-requests", headers=alice_h)
    assert req_res.status_code == 200
    reqs = req_res.json()["requests"]
    assert len(reqs) == 1
    assert reqs[0]["requester"]["username"] == "bob_builder"
    assert reqs[0]["note"] == "Love your backend architecture posts!"

    alice_notifs = await client.get("/notifications", headers=alice_h)
    assert alice_notifs.status_code == 200
    assert alice_notifs.json()["unread_count"] >= 1

    # Alice accepts Bob's request
    acc_res = await client.post(
        f"/users/requests/{bob['user']['id']}/accept", headers=alice_h
    )
    assert acc_res.status_code == 200

    # Now Bob CAN see Alice's posts and followers list
    bob_user_posts_after = await client.get("/users/alice_private/posts", headers=bob_h)
    assert bob_user_posts_after.status_code == 200
    assert len(bob_user_posts_after.json()["data"]) == 1

    bob_followers_after = await client.get(
        "/users/alice_private/followers", headers=bob_h
    )
    assert bob_followers_after.status_code == 200
    assert bob_followers_after.json()["followers"][0]["username"] == "bob_builder"

    # Bob receives follow_accepted notification and marks all read
    bob_notifs = await client.get("/notifications", headers=bob_h)
    assert any(n["type"] == "follow_accepted" for n in bob_notifs.json()["notifications"])
    read_all = await client.post("/notifications/read-all", headers=bob_h)
    assert read_all.status_code == 200
    bob_notifs_after = await client.get("/notifications", headers=bob_h)
    assert bob_notifs_after.json()["unread_count"] == 0

    # Unfollow cleans up access
    unfollow_res = await client.delete(
        f"/users/{alice['user']['id']}/follow", headers=bob_h
    )
    assert unfollow_res.status_code == 200
    assert (await client.get("/users/alice_private/posts", headers=bob_h)).status_code == 403


@pytest.mark.asyncio
async def test_posts_crud_likes_bookmarks_reposts_comments_and_explore(client):
    u1 = (
        await signup_user(
            client, "creator1", "creator1@example.com", preferred_hashtags=["#FastAPI"]
        )
    ).json()
    u2 = (
        await signup_user(
            client, "creator2", "creator2@example.com", preferred_hashtags=["#ReactNative"]
        )
    ).json()
    h1 = auth_headers(u1["access_token"])
    h2 = auth_headers(u2["access_token"])

    # Create post with image validation test
    bad_img = await client.post(
        "/posts/",
        headers=h1,
        data={"title": "Bad", "content": "Bad file"},
        files={"image": ("evil.exe", b"mz", "application/octet-stream")},
    )
    assert bad_img.status_code == 400

    # Create valid post with png image
    png_bytes = b"\x89PNG\r\n\x1a\n\x00\x00\x00\rIHDR"
    p_res = await client.post(
        "/posts/",
        headers=h1,
        data={
            "title": "Async FastAPI Patterns",
            "content": "Avoid N+1 queries with selectinload.",
            "hashtags": "#FastAPI #Python",
            "post_type": "showcase",
        },
        files={"image": ("arch.png", png_bytes, "image/png")},
    )
    assert p_res.status_code == 201
    post = p_res.json()
    post_id = post["id"]
    assert post["post_type"] == "showcase"
    assert post["image_url"].startswith("/uploads/")
    assert post["image_url"].endswith(".png")

    # Like & unlike toggle returns accurate is_liked
    like1 = await client.post(f"/posts/{post_id}/rate", headers=h2)
    assert like1.status_code == 200
    assert like1.json()["is_liked"] is True
    assert like1.json()["likes_count"] == 1

    # Feed reflects is_liked=True for creator2
    feed_u2 = await client.get("/posts/?tab=trending", headers=h2)
    assert feed_u2.status_code == 200
    assert feed_u2.json()["data"][0]["is_liked"] is True

    # Unlike toggles back to False
    like2 = await client.post(f"/posts/{post_id}/rate", headers=h2)
    assert like2.status_code == 200
    assert like2.json()["is_liked"] is False
    assert like2.json()["likes_count"] == 0

    # Bookmark toggle & list
    bm1 = await client.post(f"/posts/{post_id}/bookmark", headers=h2)
    assert bm1.status_code == 200
    assert bm1.json()["is_bookmarked"] is True
    bms = await client.get("/posts/me/bookmarks", headers=h2)
    assert len(bms.json()["data"]) == 1

    # Repost by creator2
    repost = await client.post(
        "/posts/",
        headers=h2,
        data={
            "title": "Must read on FastAPI",
            "content": "Great breakdown for mobile backends!",
            "hashtags": "#FastAPI #ReactNative",
            "post_type": "insight",
            "repost_of_id": str(post_id),
        },
    )
    assert repost.status_code == 201
    assert repost.json()["repost_of"]["id"] == post_id

    # Root comment + nested reply
    c1 = await client.post(
        f"/posts/{post_id}/comments",
        headers=h2,
        json={"content": "Super helpful!"},
    )
    assert c1.status_code == 201
    c1_id = c1.json()["id"]

    c2 = await client.post(
        f"/posts/{post_id}/comments",
        headers=h1,
        json={"content": "Thanks!", "parent_id": c1_id},
    )
    assert c2.status_code == 201
    assert c2.json()["parent_id"] == c1_id

    comments_list = await client.get(f"/posts/{post_id}/comments", headers=h2)
    assert comments_list.status_code == 200
    assert len(comments_list.json()) == 2

    # Update post (creator1 owns it; creator2 gets 403)
    forbid_upd = await client.put(
        f"/posts/{post_id}",
        headers=h2,
        data={"title": "Hacked"},
    )
    assert forbid_upd.status_code == 403

    ok_upd = await client.put(
        f"/posts/{post_id}",
        headers=h1,
        data={"title": "Async FastAPI Patterns v2"},
    )
    assert ok_upd.status_code == 200
    assert ok_upd.json()["title"] == "Async FastAPI Patterns v2"

    # Explore trending returns live hashtags & suggested users
    explore = await client.get("/explore/trending", headers=h2)
    assert explore.status_code == 200
    tags = [t["tag"] for t in explore.json()["trending_hashtags"]]
    assert "#FastAPI" in tags
    assert any(u["username"] == "creator1" for u in explore.json()["suggested_users"])

    # Delete post
    del_res = await client.delete(f"/posts/{post_id}", headers=h1)
    assert del_res.status_code == 204
    assert (await client.get(f"/posts/{post_id}", headers=h1)).status_code == 404


@pytest.mark.asyncio
async def test_pagination_search_block_decline_and_report(client):
    u1 = (await signup_user(client, "lead1", "lead1@example.com")).json()
    u2 = (
        await signup_user(client, "lead2", "lead2@example.com", is_private=True)
    ).json()
    h1 = auth_headers(u1["access_token"])
    h2 = auth_headers(u2["access_token"])

    # Create 3 posts for pagination & search
    created_ids = []
    for i in range(3):
        res = await client.post(
            "/posts/",
            headers=h1,
            data={
                "title": f"Distributed Systems Note {i}",
                "content": f"Lesson {i} on async queues",
                "hashtags": "#Systems #Backend",
                "post_type": "resource",
            },
        )
        assert res.status_code == 201
        created_ids.append(res.json()["id"])

    # Trailing-slash PUT works cleanly
    put_slash = await client.put(
        f"/posts/{created_ids[-1]}/",
        headers=h1,
        data={"title": "Distributed Systems Note 2 Edited"},
    )
    assert put_slash.status_code == 200

    # Cursor pagination
    page1 = await client.get("/posts/?limit=2", headers=h1)
    assert page1.status_code == 200
    p1_data = page1.json()
    assert len(p1_data["data"]) == 2
    assert p1_data["next_cursor"] is not None

    page2 = await client.get(
        f"/posts/?limit=2&cursor={p1_data['next_cursor']}", headers=h1
    )
    assert page2.status_code == 200
    assert len(page2.json()["data"]) == 1

    # Keyword search & report
    search = await client.get("/posts/?q=Edited&post_type=resource", headers=h1)
    assert search.status_code == 200
    assert len(search.json()["data"]) == 1

    rep = await client.post(
        f"/posts/{created_ids[0]}/report",
        headers=h2,
        json={"reason": "Spam check test"},
    )
    assert rep.status_code == 201

    # Decline follow request flow
    req = await client.post(f"/users/{u2['user']['id']}/follow", headers=h1)
    assert req.json()["status"] == "pending"
    dec = await client.post(
        f"/users/requests/{u1['user']['id']}/decline", headers=h2
    )
    assert dec.status_code == 200

    # Block user removes follow & blocks profile/follow
    blk = await client.post(f"/users/{u1['user']['id']}/block", headers=h2)
    assert blk.status_code == 200
    blocked_follow = await client.post(
        f"/users/{u2['user']['id']}/follow", headers=h1
    )
    assert blocked_follow.status_code == 403
    unblk = await client.delete(f"/users/{u1['user']['id']}/block", headers=h2)
    assert unblk.status_code == 200
