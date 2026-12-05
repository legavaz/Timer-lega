import { auth } from "@/auth";
import { prisma } from "@/lib/prisma";
import { getObject } from "@/lib/storage";

export async function GET(
  _request: Request,
  { params }: { params: Promise<{ id: string }> },
) {
  const { id } = await params;
  const media = await prisma.exerciseMedia.findUnique({
    where: { id },
    include: {
      exercise: { select: { visibility: true, status: true, authorId: true } },
    },
  });

  if (!media || media.exercise.status === "REMOVED") {
    return new Response("Not found", { status: 404 });
  }

  if (media.exercise.status === "HIDDEN") {
    const session = await auth();
    const canSee =
      session?.user?.id === media.exercise.authorId || session?.user?.role === "ADMIN";
    if (!canSee) return new Response("Not found", { status: 404 });
  }

  if (media.exercise.visibility === "PRIVATE") {
    const session = await auth();
    if (session?.user?.id !== media.exercise.authorId && session?.user?.role !== "ADMIN") {
      return new Response("Not found", { status: 404 });
    }
  }

  const body = await getObject(media.storageKey);
  if (!body) return new Response("Not found", { status: 404 });

  return new Response(new Uint8Array(body), {
    headers: {
      "Content-Type": media.mime,
      "Cache-Control": "public, max-age=31536000, immutable",
    },
  });
}
