import { createClient } from '@supabase/supabase-js'

// Public, publishable values only (safe to ship to the browser; data is protected by RLS).
const SUPABASE_URL = import.meta.env.VITE_SUPABASE_URL || 'https://icxinvfoonncfajqvzeo.supabase.co'
const SUPABASE_PUBLISHABLE_KEY =
  import.meta.env.VITE_SUPABASE_PUBLISHABLE_KEY || 'sb_publishable_qvPG37BvJvOkvP5hXHZeFQ_IvvAYZ08'

export const supabase = createClient(SUPABASE_URL, SUPABASE_PUBLISHABLE_KEY)
