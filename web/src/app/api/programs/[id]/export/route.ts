import { auth } from "@/auth";
import { prisma } from "@/lib/prisma";
import { buildProgramPackage, PackageError } from "@/lib/package";

export async function GET(
  _request: Request,
  { params }: { params: Promise<{ id: string }> },
) {
  const session = await auth();
  if (!session?.user?.id) return new Response("Unauthorized", { status: 401 });
  const { id } = await params;

  const program = await prisma.program.findUnique({
    where: { id },
    include: {
      items: {
        orderBy: { position: "asc" },
        include: {
          exercise: {
            include: {
              media: { orderBy: { sortOrder: "asc" } },
              tags: { include: { tag: true } },
            },
          },
        },
      },
    },
  });

  if (!program) return new Response("Not found", { status: 404 });
  if (program.authorId !== session.user.id && session.user.role !== "ADMIN") {
    return new Response("Forbidden", { status: 403 });
  }

  try {
    const { buffer, fileName } = await buildProgramPackage(program);
    return new Response(new Uint8Array(buffer), {
      headers: {
        "Content-Type": "application/zip",
        "Content-Disposition": `attachment; filename*=UTF-8''${encodeURIComponent(fileName)}`,
        "Content-Length": String(buffer.length),
        "Cache-Control": "no-store",
      },
    });
  } catch (error) {
    if (error instanceof PackageError) {
      return new Response(error.code, { status: 413 });
    }
    console.error("package failed", error);
    return new Response("Package failed", { status: 500 });
  }
}
