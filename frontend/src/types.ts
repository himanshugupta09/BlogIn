export interface User {
  id: string;
  username: string;
  name: string;
  email?: string;
  bio?: string;
  avatar?: string;
  is_private: boolean;
  followers_count: number;
  following_count: number;
  posts_count: number;
  preferred_hashtags: string[];
  is_following?: boolean;
  is_requested?: boolean;
}

export interface Comment {
  id: string;
  post_id: string;
  author: User;
  content: string;
  created_at: string;
}

export interface Post {
  id: string;
  author: User;
  title: string;
  content: string;
  image_url?: string;
  hashtags: string[];
  created_at: string;
  likes_count: number;
  is_liked?: boolean;
  comments_count: number;
  comments?: Comment[];
}

export interface AuthResponse {
  access_token: string;
  token_type: string;
  user: User;
}

export interface SignupData {
  username: string;
  name: string;
  email: string;
  password: string;
  is_private?: boolean;
  preferred_hashtags: string[];
  bio?: string;
  avatar?: string;
}

export interface LoginData {
  username: string;
  password: string;
}

export interface CreatePostData {
  title: string;
  content: string;
  hashtags: string[];
  published?: boolean;
  image?: File | null;
  image_url?: string;
}

export interface FollowRequest {
  id: string;
  requester: User;
  created_at: string;
  status: 'pending' | 'accepted' | 'rejected';
}

export interface AppNotification {
  id: string | number;
  recipient_id: string | number;
  actor_id: string | number;
  type: string;
  message: string;
  created_at: string;
  actor?: User;
}

