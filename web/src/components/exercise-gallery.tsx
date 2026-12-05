"use client";

import { useState } from "react";
import { Image as ImageIcon } from "lucide-react";

type Media = { id: string; kind: "IMAGE" | "GIF"; mime: string };

export function ExerciseGallery({ media, name }: { media: Media[]; name: string }) {
  const [active, setActive] = useState(0);
  if (!media.length) {
    return (
      <div className="grid aspect-[4/3] place-items-center rounded-[1.5rem] border border-border bg-surface-2 text-muted">
        <ImageIcon className="size-10" />
      </div>
    );
  }
  const current = media[Math.min(active, media.length - 1)];

  return (
    <div className="space-y-3">
      <div className="overflow-hidden rounded-[1.5rem] border border-border bg-black">
        <img
          src={`/api/media/${current.id}`}
          alt={name}
          className="aspect-[4/3] w-full object-contain"
        />
      </div>
      {media.length > 1 ? (
        <div className="grid grid-cols-5 gap-2">
          {media.map((item, index) => (
            <button
              key={item.id}
              type="button"
              onClick={() => setActive(index)}
              className={`overflow-hidden rounded-xl border transition ${
                index === active ? "border-accent" : "border-border opacity-70 hover:opacity-100"
              }`}
            >
              <img
                src={`/api/media/${item.id}`}
                alt=""
                className="aspect-square w-full object-cover"
              />
            </button>
          ))}
        </div>
      ) : null}
    </div>
  );
}
