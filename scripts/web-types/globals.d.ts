// Page globals of the web client (injected by index.html).
type Json = any;
type Query = Record<string, any>;
type Unsubscribe = () => void;

interface Video { url: string; title?: string; channelName?: string; thumbnailUrl?: string; channelId?: string; duration?: number; serviceId?: number; [key: string]: any }
interface ChannelRef { id: string; name?: string; thumbnailUrl?: string }
interface PlaylistRef { id: string; name?: string; service?: number }
interface ProgressFlags { notify?: boolean; event?: string; view?: string; auto?: boolean }

interface Api {
  under(signal: AbortSignal): Api;
  forget(): void;
  reachable(): Promise<boolean>;
  fresh(): void;
  recommendations(service: number, more?: boolean | number): Promise<Json>;
  applyRecommendations(service: number): Promise<Json>;
  home(service: number): Promise<Json>;
  feed(service: number, group?: string): Promise<Json>;
  groups(): Promise<Json>;
  notifications(options?: Query): Promise<Json>;
  history(): Promise<Json>;
  resume(id: string, view?: string, since?: number, take?: boolean): Promise<Json>;
  continueWatching(): Promise<Json>;
  library(service: number): Promise<Json>;
  downloads(): Promise<Json>;
  search(service: number, q: string, nextPage: string | null): Promise<Json>;
  searchHistory(): Promise<Json>;
  forgetSearch(q: string): Promise<Json>;
  channel(service: number, id: string, nextPage?: string | null): Promise<Json>;
  liked(): Promise<Json>;
  playlists(videoUrl?: string): Promise<Json>;
  myList(id: string): Promise<Json>;
  playlist(service: number, id: string, nextPage?: string | null): Promise<Json>;
  video(service: number, id: string, retry?: boolean): Promise<Json>;
  resetSession(): Promise<Json>;
  related(service: number, id: string, nextPage?: string | null): Promise<Json>;
  comments(service: number, id: string, nextPage?: string | null): Promise<Json>;
  state(id: string, channel?: string): Promise<Json>;
  shorts(options?: Query): Promise<Json>;
  shortsPlay(id: string): Promise<Json>;
  shortsEvent(id: string, event: string, position?: number, duration?: number): Promise<Json>;
  recap(period?: string): Promise<Json>;
  notes(options?: Query): Promise<Json>;
  note(kind: string, id: string): Promise<Json>;
  saveNote(fields: Query): Promise<Json>;
  sponsor(service: number, id: string): Promise<Json>;
  sponsorSkipped(category: string, ms: number): Promise<unknown>;
  settings(changes?: Query): Promise<Json>;
  sponsorBlock(changes?: Query): Promise<Json>;
  wellbeing(changes?: Query): Promise<Json>;
  blockedChannels(): Promise<Json>;
  profiles(switchTo?: string): Promise<Json>;
  download(action: string, service: number, id: string, choice?: Query): Promise<Json>;
  progress(id: string, service: number, position: number, duration: number, flags?: ProgressFlags): Promise<void>;
  impressions(service: number, ids: string[]): Promise<unknown>;
  onProgress(handler: (row: Json) => void): Unsubscribe;
  onHistoryChange(handler: (remote: boolean) => void): Unsubscribe;
  onContinueChange(handler: (remote: boolean) => void): Unsubscribe;
  subscribe(channel: ChannelRef, on: boolean): Promise<void>;
  notify(channel: ChannelRef, on: boolean): Promise<void>;
  block(channelUrl: string, on: boolean, name?: string): Promise<void>;
  feedback(video: Video, action: string): Promise<void>;
  dearrow(options?: { videos?: { id: string; duration?: number }[]; enabled?: boolean }): Promise<Json>;
  dislikes(options?: { id?: string; enabled?: boolean }): Promise<Json>;
  aiList(options?: { channels?: string[]; block?: string; warn?: string; allow?: string; name?: string; disallow?: string }): Promise<Json>;
  sendLink(query: Query | URLSearchParams): Promise<Json>;
  releaseLock(code: string): Promise<Json>;
  danmaku(url: string): Promise<Json>;
  liveChat(url: string, since: number | null): Promise<Json>;
  handoff(url: string, t: number, d: number, title: string, view?: string): Promise<string | undefined>;
  castDevices(scan?: boolean): Promise<Json>;
  castStart(usn: string, url: string, t: number, title: string): Promise<void>;
  castStop(): Promise<void>;
  watchLater(video: Video, on: boolean): Promise<void>;
  rate(video: Video, action: string): Promise<void>;
  removeFromHistory(video: Video): Promise<void>;
  playlistSet(playlist: string, video: Video, on: boolean): Promise<Json>;
  playlistCreate(name: string, video?: Video): Promise<Json>;
  playlistRename(playlist: string, name: string): Promise<Json>;
  playlistDelete(playlist: string): Promise<Json>;
  bookmarkPlaylist(playlist: PlaylistRef, on: boolean): Promise<void>;
}

interface Window { FATHOM_CONFIG: any; FATHOM_STRINGS: any; FATHOM_setTheme: any }
