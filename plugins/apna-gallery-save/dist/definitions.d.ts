export interface ApnaGalleryPlugin {
  saveToGallery(options: { url: string; filename: string }): Promise<{ saved: boolean; displayName: string }>;
}
