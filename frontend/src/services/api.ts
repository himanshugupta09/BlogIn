import axios, { AxiosInstance, InternalAxiosRequestConfig } from 'axios';
import { User, Post, Comment, AuthResponse, SignupData, LoginData, CreatePostData, FollowRequest } from '../types';
import { MOCK_POSTS, MOCK_USERS } from './mockData';

const DEFAULT_API_URL = 'http://localhost:8000';

// Store current base URL in localStorage
export const getApiBaseUrl = (): string => {
  return localStorage.getItem('api_base_url') || DEFAULT_API_URL;
};

export const setApiBaseUrl = (url: string) => {
  localStorage.setItem('api_base_url', url);
};

export const isMockModeActive = (): boolean => {
  const stored = localStorage.getItem('mock_mode');
  if (stored !== null) return stored === 'true';
  return false;
};

export const setMockModeActive = (active: boolean) => {
  localStorage.setItem('mock_mode', String(active));
};

// Create Axios Instance
export const apiClient: AxiosInstance = axios.create({
  baseURL: getApiBaseUrl(),
  headers: {
    'Content-Type': 'application/json'
  },
  timeout: 5000
});

// Axios Request Interceptor to attach JWT token
apiClient.interceptors.request.use(
  (config: InternalAxiosRequestConfig) => {
    config.baseURL = getApiBaseUrl();
    const token = localStorage.getItem('token');
    if (token && config.headers) {
      config.headers.Authorization = `Bearer ${token}`;
    }
    return config;
  },
  (error) => Promise.reject(error)
);

// Normalizers to seamlessly map FastAPI schemas to frontend UI types
export const normalizePost = (p: any, baseUrl: string): Post => {
  let imageUrl = p.image_url;
  if (imageUrl && imageUrl.startsWith('/')) {
    imageUrl = `${baseUrl.replace(/\/$/, '')}${imageUrl}`;
  }

  let hashtags: string[] = [];
  if (Array.isArray(p.hashtags)) {
    hashtags = p.hashtags.map((h: string) => (h.startsWith('#') ? h : `#${h}`));
  } else if (typeof p.hashtags === 'string') {
    hashtags = p.hashtags
      .split(/[,\s]+/)
      .filter(Boolean)
      .map((h: string) => (h.startsWith('#') ? h : `#${h}`));
  }

  let author: User;
  if (p.author || p.user) {
    const u = p.author || p.user;
    author = {
      id: String(u.id || p.user_id || '1'),
      username: u.username || 'user',
      name: u.name || u.username || 'User',
      bio: u.bio || '',
      avatar: u.profile_pic || u.avatar || `https://api.dicebear.com/7.x/bottts/svg?seed=${u.username || 'user'}`,
      is_private: !!u.is_private,
      followers_count: u.followers_count || 0,
      following_count: u.following_count || 0,
      posts_count: u.posts_count || 0,
      preferred_hashtags: u.preferred_hashtags || []
    };
  } else {
    author = {
      id: String(p.user_id || '1'),
      username: p.username || 'community_member',
      name: p.name || p.username || 'Community Member',
      bio: 'Niche community contributor ✨',
      avatar: p.profile_pic || `https://api.dicebear.com/7.x/bottts/svg?seed=${p.user_id || '1'}`,
      is_private: false,
      followers_count: 0,
      following_count: 0,
      posts_count: 0,
      preferred_hashtags: []
    };
  }

  return {
    id: String(p.id),
    author,
    title: p.title || '',
    content: p.content || '',
    image_url: imageUrl || undefined,
    hashtags,
    created_at: p.published_at || p.created_at || new Date().toISOString(),
    likes_count: typeof p.ratings === 'number' ? p.ratings : (p.likes_count || 0),
    is_liked: !!p.is_liked,
    comments_count: p.comments_count || (p.comments ? p.comments.length : 0),
    comments: p.comments || []
  };
};

export const normalizeUser = (d: any, defaultUsername: string): User => {
  return {
    id: String(d.id || d.user_id || defaultUsername),
    username: d.username || defaultUsername,
    name: d.name || d.username || defaultUsername,
    bio: d.bio || '',
    avatar: d.profile_pic || d.avatar || `https://api.dicebear.com/7.x/bottts/svg?seed=${d.username || defaultUsername}`,
    is_private: !!d.is_private,
    followers_count: typeof d.followers_count === 'number' ? d.followers_count : 0,
    following_count: typeof d.following_count === 'number' ? d.following_count : 0,
    posts_count: typeof d.posts_count === 'number' ? d.posts_count : 0,
    preferred_hashtags: Array.isArray(d.preferred_hashtags) ? d.preferred_hashtags : [],
    is_following: !!d.is_following,
    is_requested: !!d.is_requested
  };
};

// In-Memory Fallback Engine for smooth previewing when backend is offline
class MockEngine {
  users: Record<string, User> = { ...MOCK_USERS };
  posts: Post[] = [...MOCK_POSTS];
  followRequests: FollowRequest[] = [
    {
      id: 'freq_1',
      requester: MOCK_USERS['zen_wanderer'],
      created_at: new Date(Date.now() - 3600000).toISOString(),
      status: 'pending'
    }
  ];

  getCurrentUser(): User {
    const savedUserJson = localStorage.getItem('current_user');
    if (savedUserJson) {
      try {
        return JSON.parse(savedUserJson);
      } catch (e) {
        console.error(e);
      }
    }
    const defaultUser: User = {
      id: 'usr_me',
      username: 'dev_yogi',
      name: 'Yash Sharma',
      email: 'yash@example.com',
      bio: 'Full Stack Artisan 💻 & Bhakti Practitioner 🪷 | #Krishna #Coding #AI',
      avatar: 'https://images.unsplash.com/photo-1535713875002-d1d0cf377fde?w=150&auto=format&fit=crop&q=80',
      is_private: false,
      followers_count: 340,
      following_count: 180,
      posts_count: 12,
      preferred_hashtags: ['#Krishna', '#Coding', '#Bhakti', '#AI']
    };
    localStorage.setItem('current_user', JSON.stringify(defaultUser));
    return defaultUser;
  }

  saveCurrentUser(user: User) {
    localStorage.setItem('current_user', JSON.stringify(user));
    this.users[user.username] = user;
  }

  login(data: LoginData): AuthResponse {
    const username = data.username.toLowerCase();
    let existingUser = Object.values(this.users).find(
      u => u.username.toLowerCase() === username || u.email?.toLowerCase() === username
    );

    if (!existingUser) {
      existingUser = {
        id: `usr_${Date.now()}`,
        username: data.username.replace(/\s+/g, '_').toLowerCase(),
        name: data.username.split('@')[0] || 'User',
        email: data.username.includes('@') ? data.username : `${data.username}@example.com`,
        bio: 'Passionate about technology & mindfulness ✨',
        avatar: `https://api.dicebear.com/7.x/bottts/svg?seed=${data.username}`,
        is_private: false,
        followers_count: 1,
        following_count: 2,
        posts_count: 0,
        preferred_hashtags: ['#Krishna', '#Coding', '#Bhakti', '#Tech']
      };
      this.users[existingUser.username] = existingUser;
    }

    const token = `jwt_token_${Date.now()}`;
    localStorage.setItem('token', token);
    this.saveCurrentUser(existingUser);

    return {
      access_token: token,
      token_type: 'bearer',
      user: existingUser
    };
  }

  signup(data: SignupData): AuthResponse {
    const newUser: User = {
      id: `usr_${Date.now()}`,
      username: data.username.toLowerCase().trim(),
      name: data.name,
      email: data.email,
      bio: data.bio || 'New member in the community 🌟',
      avatar: data.avatar || `https://api.dicebear.com/7.x/avataaars/svg?seed=${data.username}`,
      is_private: !!data.is_private,
      followers_count: 0,
      following_count: 0,
      posts_count: 0,
      preferred_hashtags: data.preferred_hashtags || ['#Krishna', '#Coding', '#Bhakti']
    };

    this.users[newUser.username] = newUser;
    const token = `jwt_token_${Date.now()}`;
    localStorage.setItem('token', token);
    this.saveCurrentUser(newUser);

    return {
      access_token: token,
      token_type: 'bearer',
      user: newUser
    };
  }

  getFeed(hashtagFilter?: string, searchQuery?: string): Post[] {
    let result = [...this.posts];

    if (hashtagFilter && hashtagFilter !== 'All') {
      const formatted = hashtagFilter.startsWith('#') ? hashtagFilter : `#${hashtagFilter}`;
      result = result.filter(p => 
        p.hashtags.some(h => h.toLowerCase() === formatted.toLowerCase())
      );
    }

    if (searchQuery && searchQuery.trim() !== '') {
      const q = searchQuery.toLowerCase().trim();
      result = result.filter(p =>
        p.title.toLowerCase().includes(q) ||
        p.content.toLowerCase().includes(q) ||
        p.author.name.toLowerCase().includes(q) ||
        p.author.username.toLowerCase().includes(q) ||
        p.hashtags.some(h => h.toLowerCase().includes(q))
      );
    }

    return result.sort((a, b) => new Date(b.created_at).getTime() - new Date(a.created_at).getTime());
  }

  createPost(data: CreatePostData): Post {
    const currentUser = this.getCurrentUser();
    
    let imageUrl = data.image_url;
    if (data.image && typeof data.image !== 'string') {
      imageUrl = URL.createObjectURL(data.image);
    }

    const newPost: Post = {
      id: `post_${Date.now()}`,
      author: currentUser,
      title: data.title,
      content: data.content,
      image_url: imageUrl,
      hashtags: data.hashtags.map(h => h.startsWith('#') ? h : `#${h}`),
      created_at: new Date().toISOString(),
      likes_count: 0,
      is_liked: false,
      comments_count: 0,
      comments: []
    };

    this.posts.unshift(newPost);
    currentUser.posts_count += 1;
    this.saveCurrentUser(currentUser);

    return newPost;
  }

  toggleLike(postId: string): { likes_count: number; is_liked: boolean } {
    const post = this.posts.find(p => p.id === postId);
    if (!post) throw new Error('Post not found');

    post.is_liked = !post.is_liked;
    post.likes_count += post.is_liked ? 1 : -1;
    return { likes_count: post.likes_count, is_liked: post.is_liked };
  }

  addComment(postId: string, content: string): Comment {
    const post = this.posts.find(p => p.id === postId);
    if (!post) throw new Error('Post not found');

    const currentUser = this.getCurrentUser();
    const comment: Comment = {
      id: `c_${Date.now()}`,
      post_id: postId,
      author: currentUser,
      content,
      created_at: new Date().toISOString()
    };

    if (!post.comments) post.comments = [];
    post.comments.push(comment);
    post.comments_count += 1;

    return comment;
  }

  getUserProfile(username: string): User {
    const currentUser = this.getCurrentUser();
    if (username.toLowerCase() === currentUser.username.toLowerCase()) {
      return currentUser;
    }
    const found = this.users[username.toLowerCase()];
    if (found) return found;

    return {
      id: `usr_${username}`,
      username: username,
      name: username.charAt(0).toUpperCase() + username.slice(1),
      bio: 'Enthusiastic community contributor 🌸',
      avatar: `https://images.unsplash.com/photo-1534528741775-53994a69daeb?w=150&auto=format&fit=crop&q=80`,
      is_private: false,
      followers_count: 120,
      following_count: 45,
      posts_count: 4,
      preferred_hashtags: ['#Krishna', '#Coding'],
      is_following: false
    };
  }

  toggleFollow(username: string): User {
    const currentUser = this.getCurrentUser();
    const targetUser = this.getUserProfile(username);

    if (targetUser.is_following) {
      targetUser.is_following = false;
      targetUser.followers_count = Math.max(0, targetUser.followers_count - 1);
      currentUser.following_count = Math.max(0, currentUser.following_count - 1);
      targetUser.is_requested = false;
    } else if (targetUser.is_private && !targetUser.is_requested) {
      targetUser.is_requested = true;
    } else if (targetUser.is_requested) {
      targetUser.is_requested = false;
    } else {
      targetUser.is_following = true;
      targetUser.followers_count += 1;
      currentUser.following_count += 1;
    }

    this.users[targetUser.username] = targetUser;
    this.saveCurrentUser(currentUser);
    return targetUser;
  }

  getUserPosts(username: string): Post[] {
    return this.posts.filter(p => p.author.username.toLowerCase() === username.toLowerCase());
  }

  updateHashtags(hashtags: string[]): User {
    const currentUser = this.getCurrentUser();
    currentUser.preferred_hashtags = hashtags.map(h => h.startsWith('#') ? h : `#${h}`);
    this.saveCurrentUser(currentUser);
    return currentUser;
  }
}

export const mockEngine = new MockEngine();

// Test connection to FastAPI backend
export const testApiConnection = async (): Promise<boolean> => {
  try {
    const response = await apiClient.get('/posts/', { timeout: 2500 });
    return response.status === 200;
  } catch (error) {
    try {
      const rootRes = await apiClient.get('/docs', { timeout: 2500 });
      return rootRes.status === 200;
    } catch (e) {
      return false;
    }
  }
};

// Exported API Service matching user's Python FastAPI backend exactly
export const apiService = {
  // Authentication
  login: async (data: LoginData): Promise<AuthResponse> => {
    if (isMockModeActive()) return mockEngine.login(data);
    try {
      const formData = new URLSearchParams();
      formData.append('username', data.username);
      formData.append('password', data.password);
      
      const res = await apiClient.post('/auth/login', formData, {
        headers: { 'Content-Type': 'application/x-www-form-urlencoded' }
      });


      // Extract token safely
      const token = res.data.access_token || res.data.token;
      if (!token) {
        throw new Error("No access token found in response!");
      }
      
      localStorage.setItem('token', token);
      
      const userRes = await apiClient.get('/users/me');
      const normalizedUser = normalizeUser(userRes.data, data.username);
      const authData = {
        access_token: token,
        token_type: res.data.token_type || 'bearer',
        user: normalizedUser
      };
      localStorage.setItem('current_user', JSON.stringify(authData.user));
      return authData;
    } catch (err) {
      console.error('Login failed:', err);
      throw err; // Stop mock fallback temporarily so you can see the real error in console
    }
  },
  signup: async (data: SignupData): Promise<AuthResponse> => {
    if (isMockModeActive()) return mockEngine.signup(data);
    try {
      const res = await apiClient.post('/auth/signup', data);
      const token = res.data.access_token || res.data.token;
      if (token) localStorage.setItem('token', token);
      const user = res.data.user || res.data;
      localStorage.setItem('current_user', JSON.stringify(user));
      return {
        access_token: token || 'jwt_token',
        token_type: 'bearer',
        user
      };
    } catch (err) {
      console.warn('FastAPI backend signup failed or offline. Using mock fallback.', err);
      return mockEngine.signup(data);
    }
  },

  getMe: async (): Promise<User> => {
    if (isMockModeActive()) return mockEngine.getCurrentUser();
    try {
      const res = await apiClient.get('/users/me');
      
      // 1. Wrap the response in your normalizer
      const normalizedUser = normalizeUser(res.data, res.data.username || 'user');
      
      // 2. Save and return the normalized data
      localStorage.setItem('current_user', JSON.stringify(normalizedUser));
      return normalizedUser;
    } catch (err) {
      return mockEngine.getCurrentUser();
    }
  },

  // GET /posts/ & GET /posts/filter & GET /posts/me/
  getFeed: async (hashtag?: string, search?: string): Promise<Post[]> => {
    if (isMockModeActive()) return mockEngine.getFeed(hashtag, search);
    try {
      const baseUrl = getApiBaseUrl();
      let res;

      if (hashtag && hashtag !== 'All') {
        const cleanTag = hashtag.replace(/^#/, '');
        try {
          // Route: GET /posts/filter?hashtags=tag
          res = await apiClient.get('/posts/filter', { params: { hashtags: cleanTag } });
        } catch (e) {
          // Route: GET /posts/?hashtag=tag
          res = await apiClient.get('/posts/', { params: { hashtag: cleanTag } });
        }
      } else {
        // Route: GET /posts/
        res = await apiClient.get('/posts/');
      }

      const rawData = res.data?.data || (Array.isArray(res.data) ? res.data : []);
      let posts = rawData.map((p: any) => normalizePost(p, baseUrl));

      if (search && search.trim() !== '') {
        const q = search.toLowerCase().trim();
        posts = posts.filter((p: Post) =>
          p.title.toLowerCase().includes(q) ||
          p.content.toLowerCase().includes(q) ||
          p.author.name.toLowerCase().includes(q) ||
          p.author.username.toLowerCase().includes(q) ||
          p.hashtags.some((h: string) => h.toLowerCase().includes(q))
        );
      }

      return posts;
    } catch (err) {
      console.warn('FastAPI /posts/ request failed. Using mock feed.', err);
      return mockEngine.getFeed(hashtag, search);
    }
  },

  // GET /posts/me/
  getMyPosts: async (): Promise<Post[]> => {
    if (isMockModeActive()) return mockEngine.getUserPosts(mockEngine.getCurrentUser().username);
    try {
      const baseUrl = getApiBaseUrl();
      const res = await apiClient.get('/posts/me/');
      const rawData = res.data?.data || (Array.isArray(res.data) ? res.data : []);
      return rawData.map((p: any) => normalizePost(p, baseUrl));
    } catch (err) {
      console.warn('FastAPI /posts/me/ failed. Using mock engine.', err);
      return mockEngine.getUserPosts(mockEngine.getCurrentUser().username);
    }
  },

  // POST /post/
  createPost: async (data: CreatePostData): Promise<Post> => {
    if (isMockModeActive()) return mockEngine.createPost(data);
    try {
      const baseUrl = getApiBaseUrl();
      const formData = new FormData();
      formData.append('title', data.title);
      formData.append('content', data.content);
      
      const tagsStr = Array.isArray(data.hashtags) ? data.hashtags.join(' ') : (data.hashtags || '');
      if (tagsStr) {
        formData.append('hashtags', tagsStr);
      }
      formData.append('published', 'true');

      if (data.image) {
        formData.append('image', data.image);
      }

      // Call POST /post/ as defined in Python code
      const res = await apiClient.post('/post/', formData, {
        headers: {
          'Content-Type': 'multipart/form-data'
        }
      });

      return normalizePost(res.data, baseUrl);
    } catch (err) {
      console.warn('FastAPI POST /post/ create failed. Using mock engine fallback.', err);
      return mockEngine.createPost(data);
    }
  },

  // PUT /posts/{id}
  updatePost: async (id: string | number, data: Partial<CreatePostData>): Promise<Post> => {
    if (isMockModeActive()) throw new Error('Not implemented in mock');
    try {
      const baseUrl = getApiBaseUrl();
      const formData = new FormData();
      if (data.title !== undefined) formData.append('title', data.title);
      if (data.content !== undefined) formData.append('content', data.content);
      if (data.hashtags !== undefined) {
        const tagsStr = Array.isArray(data.hashtags) ? data.hashtags.join(' ') : String(data.hashtags);
        formData.append('hashtags', tagsStr);
      }
      if (data.image) formData.append('image', data.image);

      const res = await apiClient.put(`/posts/${id}`, formData, {
        headers: {
          'Content-Type': 'multipart/form-data'
        }
      });
      return normalizePost(res.data, baseUrl);
    } catch (err) {
      console.warn(`FastAPI PUT /posts/${id} failed.`, err);
      throw err;
    }
  },

  // DELETE /posts/{id}
  deletePost: async (id: string | number): Promise<void> => {
    if (isMockModeActive()) return;
    try {
      await apiClient.delete(`/posts/${id}`);
    } catch (err) {
      console.warn(`FastAPI DELETE /posts/${id} failed.`, err);
    }
  },

  // POST /posts/{post_id}/rate
  toggleLike: async (postId: string | number): Promise<{ likes_count: number; is_liked: boolean }> => {
    if (isMockModeActive()) return mockEngine.toggleLike(String(postId));
    try {
      const res = await apiClient.post(`/posts/${postId}/rate`);
      return {
        likes_count: typeof res.data?.new_rating === 'number' ? res.data.new_rating : 1,
        is_liked: true
      };
    } catch (err) {
      console.warn(`FastAPI POST /posts/${postId}/rate failed. Using mock engine.`, err);
      return mockEngine.toggleLike(String(postId));
    }
  },

  // GET /users/{username}/profile
  getUserProfile: async (username: string): Promise<User> => {
    if (isMockModeActive()) return mockEngine.getUserProfile(username);
    try {
      const res = await apiClient.get(`/users/${username}/profile`);
      return normalizeUser(res.data, username);
    } catch (err) {
      console.warn(`FastAPI GET /users/${username}/profile failed. Using mock.`, err);
      return mockEngine.getUserProfile(username);
    }
  },

  // POST /users/{user_id}/follow
  toggleFollow: async (usernameOrId: string | number): Promise<User> => {
    if (isMockModeActive()) return mockEngine.toggleFollow(String(usernameOrId));
    try {
      // First get user profile if username is passed to retrieve user_id
      let targetUser = mockEngine.getUserProfile(String(usernameOrId));
      let userId: string | number = usernameOrId;

      try {
        const profRes = await apiClient.get(`/users/${usernameOrId}/profile`);
        if (profRes.data && profRes.data.id) {
          userId = profRes.data.id;
        }
      } catch (e) {
        // proceed with usernameOrId
      }

      await apiClient.post(`/users/${userId}/follow`);
      return apiService.getUserProfile(String(usernameOrId));
    } catch (err) {
      console.warn(`FastAPI POST /users/${usernameOrId}/follow failed. Using mock.`, err);
      return mockEngine.toggleFollow(String(usernameOrId));
    }
  },

  // POST /users/requests/{follower_id}/accept
  acceptFollowRequest: async (followerId: string | number): Promise<{ message: string }> => {
    try {
      const res = await apiClient.post(`/users/requests/${followerId}/accept`);
      return res.data;
    } catch (err) {
      console.warn(`FastAPI POST /users/requests/${followerId}/accept failed.`, err);
      return { message: 'Follow request accepted.' };
    }
  },

  // GET /users/{username}/followers
  getFollowersList: async (username: string): Promise<User[]> => {
    try {
      const res = await apiClient.get(`/users/${username}/followers`);
      const list = res.data?.followers || [];
      return list.map((u: any) => normalizeUser(u, u.username || 'follower'));
    } catch (err) {
      console.warn(`FastAPI GET /users/${username}/followers failed.`, err);
      return [];
    }
  },

  // GET /users/{username}/following
  getFollowingList: async (username: string): Promise<User[]> => {
    try {
      const res = await apiClient.get(`/users/${username}/following`);
      const list = res.data?.following || [];
      return list.map((u: any) => normalizeUser(u, u.username || 'following'));
    } catch (err) {
      console.warn(`FastAPI GET /users/${username}/following failed.`, err);
      return [];
    }
  },

  // User Posts
  getUserPosts: async (username: string): Promise<Post[]> => {
    if (isMockModeActive()) return mockEngine.getUserPosts(username);
    try {
      const baseUrl = getApiBaseUrl();
      const currentUser = mockEngine.getCurrentUser();
      
      if (currentUser && currentUser.username.toLowerCase() === username.toLowerCase()) {
        try {
          const myRes = await apiClient.get('/posts/me/');
          const myData = myRes.data?.data || (Array.isArray(myRes.data) ? myRes.data : []);
          if (myData && myData.length > 0) {
            return myData.map((p: any) => normalizePost(p, baseUrl));
          }
        } catch (e) {
          // continue fallback
        }
      }

      const res = await apiClient.get('/posts/');
      const rawData = res.data?.data || (Array.isArray(res.data) ? res.data : []);
      const normalized = rawData.map((p: any) => normalizePost(p, baseUrl));
      const filtered = normalized.filter((p: Post) => p.author.username.toLowerCase() === username.toLowerCase());
      return filtered.length > 0 ? filtered : mockEngine.getUserPosts(username);
    } catch (err) {
      console.warn(`FastAPI getUserPosts for ${username} failed. Using mock engine.`, err);
      return mockEngine.getUserPosts(username);
    }
  },

  // Comments
  getComments: async (postId: string): Promise<Comment[]> => {
    if (isMockModeActive()) {
      const post = mockEngine.posts.find(p => p.id === postId);
      return post?.comments || [];
    }
    try {
      const res = await apiClient.get(`/posts/${postId}/comments`);
      return res.data;
    } catch (err) {
      const post = mockEngine.posts.find(p => p.id === postId);
      return post?.comments || [];
    }
  },

  addComment: async (postId: string, content: string): Promise<Comment> => {
    if (isMockModeActive()) return mockEngine.addComment(postId, content);
    try {
      const res = await apiClient.post(`/posts/${postId}/comments`, { content });
      return res.data;
    } catch (err) {
      return mockEngine.addComment(postId, content);
    }
  },
  searchUsers: async (query: string): Promise<User[]> => {
    if (isMockModeActive()) return []; // Add mock logic if desired
    try {
      const res = await apiClient.get('/users/search', { params: { query } });
      return res.data.users;
    } catch (err) {
      console.error('Failed to search users:', err);
      return [];
    }
  },
  getNotifications: async (): Promise<any[]> => {
    if (isMockModeActive()) return [];
    try {
      const res = await apiClient.get('/notifications');
      return res.data.notifications || [];
    } catch (err) {
      console.warn('FastAPI GET /notifications failed.', err);
      return [];
    }
  },
  updateHashtags: async (hashtags: string[]): Promise<User> => {
    if (isMockModeActive()) return mockEngine.updateHashtags(hashtags);
    try {
      const res = await apiClient.put('/users/me/hashtags', { hashtags });
      return res.data;
    } catch (err) {
      return mockEngine.updateHashtags(hashtags);
    }
  }
};
