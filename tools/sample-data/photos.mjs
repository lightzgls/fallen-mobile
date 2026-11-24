// Download a small, credited collection of actual photographs for local fixtures.
import { mkdir, readFile, writeFile } from "node:fs/promises";
import { dirname, resolve } from "node:path";
import { fileURLToPath } from "node:url";
const dir = resolve(
  dirname(fileURLToPath(import.meta.url)),
  "../../.local/sample-data/photos",
);
await mkdir(dir, { recursive: true });
const sources = [
  {
    key: "breakfast",
    author: "Martin Baron",
    page: "https://unsplash.com/photos/iFR8hUWJYYs",
    image: "https://images.unsplash.com/photo-1675308093522-a75ea61ba57c",
  },
  {
    key: "conversation",
    author: "Leslie Jones",
    page: "https://unsplash.com/photos/OrGsX7eXsqE",
    image: "https://images.unsplash.com/photo-1551801679-787f2accc402",
  },
  {
    key: "travel",
    author: "al fakhry",
    page: "https://unsplash.com/photos/train-at-a-station-platform-with-a-person-walking-KwBYKzvPPTA",
    image: "https://images.unsplash.com/photo-1755239789510-f944ceea8501",
  },
  {
    key: "work",
    author: "Campaign Creators",
    page: "https://unsplash.com/photos/man-standing-in-front-of-people-sitting-beside-table-with-laptop-computers-gMsnXqILjp4",
    image: "https://images.unsplash.com/photo-1542744173-8e7e53415bb0",
  },
  {
    key: "study",
    author: "Jamie Taylor",
    page: "https://unsplash.com/photos/books-organized-in-a-shelf--9C3TMXwQjQ",
    image: "https://images.unsplash.com/photo-1468273519810-d3fe4c125cdb",
  },
  {
    key: "nature",
    author: "Antje Winkler",
    page: "https://unsplash.com/photos/a-shaded-forest-path-bathed-in-sunlight-8cH5aFnggnk",
    image: "https://images.unsplash.com/photo-1769198751951-f5eaa34613d3",
  },
  {
    key: "technology",
    author: "Kevin Bhagat",
    page: "https://unsplash.com/photos/laptop-on-desk-edMu3cQKrho",
    image: "https://images.unsplash.com/photo-1535341000823-01aa350a4fbb",
  },
  {
    key: "feelings",
    author: "Alexander Lunyov",
    page: "https://unsplash.com/photos/person-walking-on-a-forest-path-KGv2NvNfLa8",
    image: "https://images.unsplash.com/photo-1775716021167-e8133881470a",
  },
];
for (const source of sources) {
  const file = resolve(dir, source.key + ".jpg");
  try {
    if ((await readFile(file)).length > 1000) {
      console.log("Cached photo: " + source.key);
      continue;
    }
  } catch {}
  if (!source.image) {
    const response = await fetch(source.page);
    if (!response.ok) throw new Error("Photo page failed: " + source.page);
    const html = await response.text();
    const tags = html.match(/<meta\b[^>]*>/gi) ?? [];
    const imageTag = tags.find((tag) => /property="og:image"/.test(tag));
    source.image = imageTag
      ?.match(/content="([^"]+)"/)?.[1]
      ?.replaceAll("&amp;", "&");
    if (!source.image) throw new Error("Missing photo URL for " + source.key);
  }
  const url = new URL(source.image);
  url.search = "auto=format&fit=crop&w=1000&h=700&q=85";
  const response = await fetch(url);
  if (!response.ok) throw new Error("Photo download failed: " + source.key);
  const bytes = Buffer.from(await response.arrayBuffer());
  if (bytes.length < 1000) throw new Error("Invalid image");
  await writeFile(file, bytes);
  console.log("Downloaded photo: " + source.key);
}
await writeFile(
  resolve(dir, "credits.json"),
  JSON.stringify({ license: "https://unsplash.com/license", sources }, null, 2),
);
