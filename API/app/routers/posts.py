from datetime import datetime, timezone
import shutil
from typing import Optional

from fastapi import APIRouter, Depends, File, Form, HTTPException, Response, UploadFile, status, Query
from sqlalchemy.orm import Session
from sqlalchemy import or_, and_

from app.auth import get_current_user
from app.database import get_db
from app.models import Post, User, followers_table, Comment, Notification, likes_table
from app.schema import PostCreate, ProfileUpdate, CommentCreate
from app.socket_manager import manager
from fastapi import BackgroundTasks
import asyncio

router = APIRouter(tags=["Posts"])

def trigger_ws_alert(user_id: int, message: dict):
    try:
        loop = asyncio.get_running_loop()
        loop.create_task(manager.send_personal_message(message, user_id))
    except RuntimeError:
        pass



@router.get("/users/me", status_code=status.HTTP_200_OK)
def get_logged_in_user_profile(
    current_user: User = Depends(get_current_user),
):
  return current_user

@router.get("/posts/", status_code=status.HTTP_200_OK)
def get_posts(
    db: Session = Depends(get_db), 
    current_user: User = Depends(get_current_user), 
    hashtag: Optional[str] = None,
    cursor: Optional[int] = Query(None, description="The ID of the last post fetched"),
    limit: int = Query(10, le=50, description="Number of posts to fetch")
):
    query = db.query(Post)
    
    # 1. Apply existing hashtag filter
    if hashtag:
        query = query.filter(Post.hashtags.ilike(f"%{hashtag}%"))
        
    # 2. Apply cursor condition for pagination
    if cursor:
        query = query.filter(Post.id < cursor)
        
    # 3. Order by newest first, then limit the results
    posts = query.order_by(Post.id.desc()).limit(limit).all()

    formatted_posts = []
    for p in posts:
        # Fetch the user who owns this post
        post_owner = db.query(User).filter(User.id == p.user_id).first()
        
        formatted_posts.append({
            "id": p.id,
            "title": p.title,
            "content": p.content,
            "hashtags": p.hashtags,
            "image_url": p.image_url,
            "ratings": getattr(p, 'ratings', 0),
            "published_at": getattr(p, 'published_at', None),
            "user": {  # <-- Your nested dictionary logic preserved
                "id": post_owner.id,
                "username": post_owner.username,
                "name": getattr(post_owner, 'name', post_owner.username),
                "profile_pic": getattr(post_owner, 'profile_pic', None),
                "is_private": getattr(post_owner, 'is_private', False),
            }
        })
        
    # 4. Determine the next cursor for the frontend
    next_cursor = formatted_posts[-1]["id"] if len(formatted_posts) == limit else None
        
    return {
        "data": formatted_posts,
        "next_cursor": next_cursor
    }



@router.post("/posts/", status_code=status.HTTP_201_CREATED)
def create_post(
    title: str = Form(...),
    content: str = Form(...),
    hashtags: str | None = Form(None),
    published: str = Form("true"),
    image: UploadFile | None = File(None),
    db: Session = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
  image_path = None
  if image:
    image_path = f"/uploads/{image.filename}"
    with open(f".{image_path}", "wb") as buffer:
      shutil.copyfileobj(image.file, buffer)

  new_post = Post(
      title=title,
      content=content,
      hashtags=hashtags,
      published=bool(published.lower() == "true"),
      image_url=image_path,
      user_id=current_user.id,
      published_at=datetime.now(timezone.utc)
  )

  db.add(new_post)
  db.commit()
  db.refresh(new_post)
  return new_post




@router.put("/posts/{id}", status_code=status.HTTP_200_OK)
def update_post(
    id: int,
    title: str | None = Form(None),
    content: str | None = Form(None),
    hashtags: str | None = Form(None),
    published: bool | None = Form(None),
    image: UploadFile | None = File(None),
    db: Session = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
  # 1. Fetch the existing post from the database
  post_query = db.query(Post).filter(Post.id == id)
  existing_post = post_query.first()

  if not existing_post:
    raise HTTPException(status_code=404, detail=f"Post with id {id} not found")

  if existing_post.user_id != current_user.id:
    raise HTTPException(
        status_code=403, detail="Not authorized to perform requested action"
    )

  # 2. Handle image upload if a new file is provided
  image_path = existing_post.image_url
  if image and image.filename:
    image_path = f"/uploads/{image.filename}"
    with open(f".{image_path}", "wb") as buffer:
      shutil.copyfileobj(image.file, buffer)

  # 3. Build an update dictionary dynamically using only provided fields
  update_data = {}
  if title is not None:
    update_data["title"] = title
  if content is not None:
    update_data["content"] = content
  if hashtags is not None:
    update_data["hashtags"] = hashtags
  if published is not None:
    update_data["published"] = published
  if image_path != existing_post.image_url:
    update_data["image_url"] = image_path

  # If nothing was sent to update
  if not update_data:
    return existing_post

  # 4. Perform the database update
  post_query.update(update_data, synchronize_session=False)
  db.commit()
  db.refresh(existing_post)

  return existing_post


@router.delete("/posts/{id}", status_code=status.HTTP_204_NO_CONTENT)
def delete_post(
    id: int,
    db: Session = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
  exist = db.query(Post).filter(Post.id == id).first()

  if not exist:
    raise HTTPException(
        status_code=status.HTTP_404_NOT_FOUND,
        detail=f"post with id: {id} was not found",
    )

  if exist.user_id != current_user.id:
    raise HTTPException(
        status_code=status.HTTP_403_FORBIDDEN,
        detail="Not authorized to perform requested action",
    )

  db.delete(exist)
  db.commit()
  return Response(status_code=status.HTTP_204_NO_CONTENT)


@router.post("/posts/{post_id}/rate", status_code=status.HTTP_200_OK)
def rate_post(
    post_id: int,
    background_tasks: BackgroundTasks, # <--- 1. Inject BackgroundTasks
    db: Session = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    post = db.query(Post).filter(Post.id == post_id).first()
    if not post:
        raise HTTPException(status_code=404, detail="Post not found")
        
    existing_like = db.execute(
        likes_table.select().where(
            (likes_table.c.user_id == current_user.id) & 
            (likes_table.c.post_id == post_id)
        )
    ).first()

    if existing_like:
        # UNLIKE
        db.execute(
            likes_table.delete().where(
                (likes_table.c.user_id == current_user.id) & 
                (likes_table.c.post_id == post_id)
            )
        )
        post.ratings = max(0, (post.ratings or 0) - 1)
        is_liked = False
        message = "Post unliked successfully."
    else:
        # LIKE
        db.execute(
            likes_table.insert().values(user_id=current_user.id, post_id=post_id)
        )
        post.ratings = (post.ratings or 0) + 1
        is_liked = True
        message = "Post liked successfully."
        
        # --- NEW: NOTIFICATION LOGIC ---
        # Only notify if they are liking someone else's post
        if post.user_id != current_user.id:
            # 1. Save to Database
            notif = Notification(
                recipient_id=post.user_id,
                actor_id=current_user.id,
                type="like",
                message=f"@{current_user.username} liked your post."
            )
            db.add(notif)
            
            # 2. Push Real-Time WebSocket Alert
            alert_data = {
                "type": "like",
                "message": f"@{current_user.username} liked your post: '{post.title[:15]}...'",
                "actor": current_user.username
            }
            background_tasks.add_task(trigger_ws_alert, post.user_id, alert_data)
            
    db.commit()

    return {
        "message": message,
        "new_rating": post.ratings,
        "is_liked": is_liked
    }



@router.get("/posts/filter", status_code=status.HTTP_200_OK)
def get_posts_by_hashtag(
    hashtags: str | None = None, 
    db: Session = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
  query = db.query(Post)

  if hashtags:
    cleaned_input = hashtags.replace(",", " ")
    tag_list = [tag.strip() for tag in cleaned_input.split() if tag.strip()]

    if tag_list:
      conditions = [Post.hashtags.contains(tag) for tag in tag_list]
      query = query.filter(and_(*conditions))

  posts = query.all()

  # Apply the exact same formatting fix here!
  formatted_posts = []
  for p in posts:
      # Fetch the user who owns this post
      post_owner = db.query(User).filter(User.id == p.user_id).first()
      
      formatted_posts.append({
          "id": p.id,
          "title": p.title,
          "content": p.content,
          "hashtags": p.hashtags,
          "image_url": p.image_url,
          "ratings": getattr(p, 'ratings', 0),
          "published_at": getattr(p, 'published_at', None),
          "user": {  # <-- This tells the frontend who the author is!
              "id": post_owner.id,
              "username": post_owner.username,
              "name": getattr(post_owner, 'name', post_owner.username),
              "profile_pic": getattr(post_owner, 'profile_pic', None),
              "is_private": getattr(post_owner, 'is_private', False),
          }
      })
      
  return {"data": formatted_posts}


@router.get("/users/{username}/profile", status_code=status.HTTP_200_OK)
def get_user_profile(username: str, db: Session = Depends(get_db)):
  user = db.query(User).filter(User.username == username).first()
  if not user:
    raise HTTPException(status_code=404, detail="User not found")

  # Return user data along with follower/following counts if available
  return {
      "id": user.id,
      "username": user.username,
      "bio": user.bio,
      "profile_pic": user.profile_pic,
      "is_private": user.is_private,
  }


@router.get("/posts/me/", status_code=status.HTTP_200_OK)
def get_my_posts(
    db: Session = Depends(get_db), current_user: User = Depends(get_current_user)
):
  posts = db.query(Post).filter(Post.user_id == current_user.id).all()
  
  formatted_posts = []
  for p in posts:
      formatted_posts.append({
          "id": p.id,
          "title": p.title,
          "content": p.content,
          "hashtags": p.hashtags,
          "image_url": p.image_url,
          "ratings": getattr(p, 'ratings', 0),
          "published_at": getattr(p, 'published_at', None),
          "user": {
              "id": current_user.id,
              "username": current_user.username,
              "name": getattr(current_user, 'name', current_user.username),
              "profile_pic": getattr(current_user, 'profile_pic', None),
              "is_private": getattr(current_user, 'is_private', False),
          }
      })
      
  return {"data": formatted_posts}


@router.post("/users/{user_id}/follow", status_code=status.HTTP_200_OK)
def follow_user(
    user_id: int, 
    background_tasks: BackgroundTasks, 
    db: Session = Depends(get_db), 
    current_user: User = Depends(get_current_user)
):
  if current_user.id == user_id:
    raise HTTPException(status_code=400, detail="You cannot follow yourself.")

  target_user = db.query(User).filter(User.id == user_id).first()
  if not target_user:
    raise HTTPException(status_code=404, detail="User not found")

  existing = db.execute(
      followers_table.select().where(
          (followers_table.c.follower_id == current_user.id)
          & (followers_table.c.followed_id == user_id)
      )
  ).first()

  if existing:
    if existing.status == "pending":
      return {"message": "Follow request already sent and is pending."}
    return {"message": "You are already following this user."}

  # Determine status based on profile privacy
  new_status = "pending" if target_user.is_private else "accepted"
  if new_status == "pending":
        # ... database insert ...
        
        # Send the WebSocket alert using the imported manager
        alert_data = {
            "type": "follow_request",
            "message": f"@{current_user.username} requested to follow you.",
        }
        background_tasks.add_task(trigger_ws_alert, user_id, alert_data)
        
        return {"message": "Follow request sent."}

  # Insert into the junction table
  db.execute(
      followers_table.insert().values(
          follower_id=current_user.id, followed_id=user_id, status=new_status
      )
  )
  db.commit()

  if new_status == "pending":
    return {
        "message": "Follow request sent. This account is private."
    }
  return {
      "message": f"Successfully started following {target_user.username}"
  }


@router.delete("/users/{user_id}/follow", status_code=status.HTTP_200_OK)
def unfollow_user(
    user_id: int, 
    db: Session = Depends(get_db), 
    current_user: User = Depends(get_current_user)
):
    target_user = db.query(User).filter(User.id == user_id).first()
    if not target_user:
        raise HTTPException(status_code=404, detail="User not found")
        
    existing_follow = db.execute(
        followers_table.select().where(
            (followers_table.c.follower_id == current_user.id) & 
            (followers_table.c.followed_id == user_id)
        )
    ).first()

    if existing_follow:
        db.execute(
            followers_table.delete().where(
                (followers_table.c.follower_id == current_user.id) & 
                (followers_table.c.followed_id == user_id)
            )
        )
        db.commit()
        return {"message": f"You unfollowed @{target_user.username}."}
        
    return {"message": "You are not following this user."}


@router.post("/users/requests/{follower_id}/accept", status_code=status.HTTP_200_OK)
def accept_follow_request(
    follower_id: int,
    db: Session = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
  # Update the pending request to accepted where current_user is being followed
  result = db.execute(
      followers_table.update()
      .where(
          (followers_table.c.follower_id == follower_id)
          & (followers_table.c.followed_id == current_user.id)
          & (followers_table.c.status == "pending")
      )
      .values(status="accepted")
  )
  db.commit()
  notif = Notification(
        recipient_id=follower_id,  # The original requester
        actor_id=current_user.id,
        type="follow_accepted",
        message=f"@{current_user.username} accepted your follow request!"
    )
  db.add(notif)
  db.commit()
    
  return {"message": "Follow request accepted."}



@router.get("/users/{username}/followers", status_code=status.HTTP_200_OK)
def get_followers_list(
    username: str,
    db: Session = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
  user = db.query(User).filter(User.username == username).first()
  if not user:
    raise HTTPException(status_code=404, detail="User not found")

  # Fetch all users who follow this user (with accepted status)
  follower_ids = [
      row.follower_id
      for row in db.execute(
          followers_table.select().where(
              (followers_table.c.followed_id == user.id)
              & (followers_table.c.status == "accepted")
          )
      ).fetchall()
  ]

  followers = db.query(User).filter(User.id.in_(follower_ids)).all()
  return {"followers": followers}


@router.get("/users/{username}/following", status_code=status.HTTP_200_OK)
def get_following_list(
    username: str,
    db: Session = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
  user = db.query(User).filter(User.username == username).first()
  if not user:
    raise HTTPException(status_code=404, detail="User not found")

  # Fetch all users this user is following
  followed_ids = [
      row.followed_id
      for row in db.execute(
          followers_table.select().where(
              (followers_table.c.follower_id == user.id)
              & (followers_table.c.status == "accepted")
          )
      ).fetchall()
  ]

  following = db.query(User).filter(User.id.in_(followed_ids)).all()
  return {"following": following}



@router.get("/users/{username}/followers", status_code=status.HTTP_200_OK)
def get_followers_list(
    username: str,
    db: Session = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
  user = db.query(User).filter(User.username == username).first()
  if not user:
    raise HTTPException(status_code=404, detail="User not found")

  # Fetch all users who follow this user (with accepted status)
  follower_ids = [
      row.follower_id
      for row in db.execute(
          followers_table.select().where(
              (followers_table.c.followed_id == user.id)
              & (followers_table.c.status == "accepted")
          )
      ).fetchall()
  ]

  followers = db.query(User).filter(User.id.in_(follower_ids)).all()
  return {"followers": followers}


@router.get("/users/{username}/following", status_code=status.HTTP_200_OK)
def get_following_list(
    username: str,
    db: Session = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
  user = db.query(User).filter(User.username == username).first()
  if not user:
    raise HTTPException(status_code=404, detail="User not found")

  # Fetch all users this user is following
  followed_ids = [
      row.followed_id
      for row in db.execute(
          followers_table.select().where(
              (followers_table.c.follower_id == user.id)
              & (followers_table.c.status == "accepted")
          )
      ).fetchall()
  ]

  following = db.query(User).filter(User.id.in_(followed_ids)).all()
  return {"following": following}


@router.put("/users/me/profile", status_code=status.HTTP_200_OK)
def update_user_profile(
    profile_data: ProfileUpdate,
    db: Session = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
  # 1. Handle Username Update (Ensure uniqueness)
  if profile_data.username and profile_data.username != current_user.username:
    # Check if another user already has this username
    existing_user = (
        db.query(User)
        .filter(User.username == profile_data.username)
        .first()
    )
    if existing_user:
      raise HTTPException(
          status_code=status.HTTP_400_BAD_REQUEST,
          detail="Username is already taken by another user.",
      )
    current_user.username = profile_data.username

  # 2. Update other fields if provided
  if profile_data.name is not None:
    current_user.name = profile_data.name

  if profile_data.bio is not None:
    current_user.bio = profile_data.bio

  if profile_data.profile_pic is not None:
    current_user.profile_pic = profile_data.profile_pic

  if profile_data.is_private is not None:
    current_user.is_private = profile_data.is_private

  # 3. Commit changes to database
  db.commit()
  db.refresh(current_user)

  return {
      "message": "Profile updated successfully",
      "user": {
          "id": current_user.id,
          "username": current_user.username,
          "name": current_user.name,
          "email": current_user.email,
          "bio": current_user.bio,
          "profile_pic": current_user.profile_pic,
          "is_private": current_user.is_private,
      },
  }


@router.post("/posts/{post_id}/comments", status_code=status.HTTP_201_CREATED)
def add_comment(
    post_id: int,
    comment_data: CommentCreate,
    background_tasks: BackgroundTasks, # <--- 1. Inject BackgroundTasks
    db: Session = Depends(get_db),
    current_user: User = Depends(get_current_user)
):
    post = db.query(Post).filter(Post.id == post_id).first()
    if not post:
        raise HTTPException(status_code=404, detail="Post not found")
        
    new_comment = Comment(
        content=comment_data.content,
        post_id=post_id,
        user_id=current_user.id
    )
    
    db.add(new_comment)
    
    # --- NEW: NOTIFICATION LOGIC ---
    if post.user_id != current_user.id:
        # 1. Save to Database
        notif = Notification(
            recipient_id=post.user_id,
            actor_id=current_user.id,
            type="comment",
            message=f"@{current_user.username} commented on your post."
        )
        db.add(notif)
        
        # 2. Push Real-Time WebSocket Alert
        alert_data = {
            "type": "comment",
            "message": f"@{current_user.username} commented: '{comment_data.content[:20]}...'",
            "actor": current_user.username
        }
        background_tasks.add_task(trigger_ws_alert, post.user_id, alert_data)

    db.commit()
    db.refresh(new_comment)
    
    return {
        "id": new_comment.id,
        "post_id": new_comment.post_id,
        "content": new_comment.content,
        "created_at": new_comment.created_at,
        "author": {
            "id": current_user.id,
            "username": current_user.username,
            "name": getattr(current_user, 'name', current_user.username),
            "profile_pic": getattr(current_user, 'profile_pic', None)
        }
    }



@router.get("/posts/{post_id}/comments", status_code=status.HTTP_200_OK)
def get_comments(post_id: int, db: Session = Depends(get_db)):
    comments = db.query(Comment).filter(Comment.post_id == post_id).all()
    
    formatted_comments = []
    for c in comments:
        formatted_comments.append({
            "id": c.id,
            "post_id": c.post_id,
            "content": c.content,
            "created_at": c.created_at,
            "author": {  # Keep this as 'author' so the frontend React code understands it
                "id": c.user.id,                      # Changed from c.author to c.user
                "username": c.user.username,          # Changed from c.author to c.user
                "name": getattr(c.user, 'name', c.user.username),
                "profile_pic": getattr(c.user, 'profile_pic', None)
            }
        })
        
    return formatted_comments

@router.get("/users/search", status_code=status.HTTP_200_OK)
def search_users(
    query: str, 
    db: Session = Depends(get_db),
    current_user: User = Depends(get_current_user)
):
    if not query or len(query.strip()) == 0:
        return {"users": []}
        
    # Search for matching usernames or names
    search_results = db.query(User).filter(
        or_(
            User.username.ilike(f"%{query}%")
        )
    ).limit(20).all()
    
    formatted_users = []
    for u in search_results:
        formatted_users.append({
            "id": u.id,
            "username": u.username,
            "name": getattr(u, 'name', u.username),
            "profile_pic": getattr(u, 'profile_pic', None),
            "is_private": getattr(u, 'is_private', False),
        })
        
    return {"users": formatted_users}

@router.get("/notifications", status_code=status.HTTP_200_OK)
def get_my_notifications(db: Session = Depends(get_db), current_user: User = Depends(get_current_user)):
    notifs = db.query(Notification).filter(
        Notification.recipient_id == current_user.id
    ).order_by(Notification.created_at.desc()).limit(20).all()
    
    return {"notifications": notifs}