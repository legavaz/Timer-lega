export type ExerciseCardData = {
  id: string;
  name: string;
  description: string;
  visibility: "PUBLIC" | "PRIVATE";
  status: "ACTIVE" | "HIDDEN" | "REMOVED";
  ratingAvg: number;
  ratingCount: number;
  editedAt: Date | null;
  authorName: string;
  media: { id: string; kind: "IMAGE" | "GIF" }[];
  tags: { slug: string; kind: string; nameRu: string; nameEn: string }[];
};

export type ExerciseDetailData = ExerciseCardData & {
  authorId: string;
  tagsAll: { id: string; slug: string; kind: string; nameRu: string; nameEn: string }[];
  mediaAll: {
    id: string;
    kind: "IMAGE" | "GIF";
    mime: string;
    size: number;
    width: number | null;
    height: number | null;
  }[];
};
