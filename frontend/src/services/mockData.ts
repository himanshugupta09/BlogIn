import { User, Post, Comment } from '../types';

export const INITIAL_HASHTAGS = [
  '#Krishna',
  '#Bhakti',
  '#Coding',
  '#Tech',
  '#Design',
  '#AI',
  '#Spiritual',
  '#WebDev',
  '#Meditation',
  '#ReactJS',
  '#OpenSource',
  '#Mindfulness'
];

export const MOCK_USERS: Record<string, User> = {
  arjun_dev: {
    id: 'usr_1',
    username: 'arjun_dev',
    name: 'Arjun Mehta',
    email: 'arjun@example.com',
    bio: 'Software Architect & Devotee. Building elegant systems with React & FastAPI 🚀 | Daily Bhakti practitioner 🌺',
    avatar: 'https://images.unsplash.com/photo-1534528741775-53994a69daeb?w=150&auto=format&fit=crop&q=80',
    is_private: false,
    followers_count: 1420,
    following_count: 310,
    posts_count: 28,
    preferred_hashtags: ['#Coding', '#Krishna', '#Tech', '#Bhakti'],
    is_following: false
  },
  radha_bhakt: {
    id: 'usr_2',
    username: 'radha_bhakt',
    name: 'Ananya Sharma',
    email: 'ananya@example.com',
    bio: 'Finding peace in devotional chanting, art & nature 🪷 | Spreading positivity & timeless wisdom ✨',
    avatar: 'https://images.unsplash.com/photo-1517841905240-472988babdf9?w=150&auto=format&fit=crop&q=80',
    is_private: true,
    followers_count: 890,
    following_count: 145,
    posts_count: 42,
    preferred_hashtags: ['#Krishna', '#Bhakti', '#Mindfulness', '#Spiritual'],
    is_following: false
  },
  tech_priya: {
    id: 'usr_3',
    username: 'tech_priya',
    name: 'Priya Verma',
    email: 'priya@example.com',
    bio: 'Full Stack Engineer @ AI Startup | Clean Code & Modern UI Enthusiast 💻🎨',
    avatar: 'https://images.unsplash.com/photo-1494790108377-be9c29b29330?w=150&auto=format&fit=crop&q=80',
    is_private: false,
    followers_count: 2300,
    following_count: 412,
    posts_count: 65,
    preferred_hashtags: ['#Coding', '#WebDev', '#ReactJS', '#AI'],
    is_following: true
  },
  zen_wanderer: {
    id: 'usr_4',
    username: 'zen_wanderer',
    name: 'Kabir Das',
    email: 'kabir@example.com',
    bio: 'Exploring mindfulness, quiet spaces, and thoughtful software design 🍃',
    avatar: 'https://images.unsplash.com/photo-1507003211169-0a1dd7228f2d?w=150&auto=format&fit=crop&q=80',
    is_private: true,
    followers_count: 512,
    following_count: 120,
    posts_count: 19,
    preferred_hashtags: ['#Meditation', '#Mindfulness', '#Design'],
    is_following: false,
    is_requested: true
  }
};

export const MOCK_POSTS: Post[] = [
  {
    id: 'post_101',
    author: MOCK_USERS['arjun_dev'],
    title: 'The Harmony of Devotion and Deep Focus in Engineering',
    content: 'Whether writing scalable backend services or chanting morning kirtan, true focus comes from surrender to the process. When your mind is clear and aligned, complex code becomes effortless. How do you balance spiritual grounding with fast-paced dev work?',
    image_url: 'https://images.unsplash.com/photo-1518770660439-4636190af475?w=800&auto=format&fit=crop&q=80',
    hashtags: ['#Krishna', '#Coding', '#Bhakti', '#Tech'],
    created_at: new Date(Date.now() - 2 * 3600 * 1000).toISOString(),
    likes_count: 84,
    is_liked: true,
    comments_count: 5,
    comments: [
      {
        id: 'c_1',
        post_id: 'post_101',
        author: MOCK_USERS['radha_bhakt'],
        content: 'So beautifully expressed Arjun! Karmanye vadhikaraste—focusing on effort without anxiety for the outcome is the ultimate productivity hack.',
        created_at: new Date(Date.now() - 1 * 3600 * 1000).toISOString()
      },
      {
        id: 'c_2',
        post_id: 'post_101',
        author: MOCK_USERS['tech_priya'],
        content: '100%! Taking 10 minutes of silent meditation before starting a sprint session completely resets my focus.',
        created_at: new Date(Date.now() - 30 * 60 * 1000).toISOString()
      }
    ]
  },
  {
    id: 'post_102',
    author: MOCK_USERS['radha_bhakt'],
    title: 'Divine Melody & Peaceful Morning Chanting',
    content: 'May your day be filled with peace, gratitude, and divine joy. Sharing a glimpse of this blissful morning quietude. Hare Krishna! 🪷✨',
    image_url: 'https://images.unsplash.com/photo-1545205597-3d9d02c29597?w=800&auto=format&fit=crop&q=80',
    hashtags: ['#Krishna', '#Bhakti', '#Spiritual', '#Mindfulness'],
    created_at: new Date(Date.now() - 5 * 3600 * 1000).toISOString(),
    likes_count: 142,
    is_liked: false,
    comments_count: 3,
    comments: [
      {
        id: 'c_3',
        post_id: 'post_102',
        author: MOCK_USERS['arjun_dev'],
        content: 'Hare Krishna! Such serene vibes to start the morning.',
        created_at: new Date(Date.now() - 4 * 3600 * 1000).toISOString()
      }
    ]
  },
  {
    id: 'post_103',
    author: MOCK_USERS['tech_priya'],
    title: 'Building Modern Clean Web UIs with React 19 & Tailwind v4',
    content: 'Tailwind CSS v4 introduces unified engine speeds and direct CSS import configurations. Combined with React 19 hooks and optimistic state updates, full-stack web dev has never felt smoother!',
    image_url: 'https://images.unsplash.com/photo-1555066931-4365d14bab8c?w=800&auto=format&fit=crop&q=80',
    hashtags: ['#Coding', '#Tech', '#WebDev', '#ReactJS'],
    created_at: new Date(Date.now() - 12 * 3600 * 1000).toISOString(),
    likes_count: 210,
    is_liked: false,
    comments_count: 8,
    comments: [
      {
        id: 'c_4',
        post_id: 'post_103',
        author: MOCK_USERS['arjun_dev'],
        content: 'Great post Priya! Axios interceptors with JWT state management pair perfectly with React 19 state handlers.',
        created_at: new Date(Date.now() - 10 * 3600 * 1000).toISOString()
      }
    ]
  },
  {
    id: 'post_104',
    author: MOCK_USERS['zen_wanderer'],
    title: 'Simplicity in Code and Consciousness',
    content: 'Eliminate non-essential noise. Clean architecture in software design mirror clean thought patterns in daily living.',
    image_url: 'https://images.unsplash.com/photo-1506126613408-eca07ce68773?w=800&auto=format&fit=crop&q=80',
    hashtags: ['#Design', '#Mindfulness', '#Coding'],
    created_at: new Date(Date.now() - 24 * 3600 * 1000).toISOString(),
    likes_count: 67,
    is_liked: false,
    comments_count: 1,
    comments: []
  }
];
