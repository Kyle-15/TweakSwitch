package com.tweakswitch;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.SharedConstants;
import net.minecraft.server.packs.PackType;
import org.jspecify.annotations.Nullable;

/**
 * Talks to vanillatweaks.net the same way its pickers do: reads the pack list, then asks the site to build a zip holding
 * just one pack and downloads it. Calls block, so run them off the render thread.
 */
public final class VanillaTweaks {
	public static final URI SITE = URI.create("https://vanillatweaks.net/picker/resource-packs/");
	private static final String BASE = "https://vanillatweaks.net";
	public static final String FILE_PREFIX = "VT - ";

	/** The site's three pickers. Each has its own list, icons and zip builder. */
	public enum Kind {
		RESOURCE_PACKS("rpcategories", "resourcepacks", "zipresourcepacks", FILE_PREFIX, "resource-packs"),
		DATA_PACKS("dpcategories", "datapacks", "zipdatapacks", FILE_PREFIX, "datapacks"),
		CRAFTING_TWEAKS("ctcategories", "craftingtweaks", "zipcraftingtweaks", "VT Crafting - ", "crafting-tweaks");

		private final String list;
		private final String assets;
		private final String zipper;
		final String filePrefix;
		public final URI site;

		Kind(final String list, final String assets, final String zipper, final String filePrefix, final String picker) {
			this.list = list;
			this.assets = assets;
			this.zipper = zipper;
			this.filePrefix = filePrefix;
			this.site = URI.create(BASE + "/picker/" + picker + "/");
		}
	}
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

	/**
	 * @param id           the site's internal pack name, e.g. "MZSteve"
	 * @param categoryPath dotted category slugs the site expects, e.g. "aesthetic.more-zombies"
	 * @param category     readable category, e.g. "Aesthetic › More Zombies"
	 */
	public record VtPack(
		String id, String display, String description, String categoryPath, String category, List<String> incompatible, @Nullable String previewExtension,
		@Nullable String warning, Kind kind
	) {
		public String fileName() {
			return kind.filePrefix + display.replaceAll("[\\\\/:*?\"<>|]", "_") + ".zip";
		}
	}

	private VanillaTweaks() {
	}

	/** The site groups packs by "major.minor", e.g. 26.3 for 26.3.1. */
	public static String siteVersion() {
		String name = SharedConstants.getCurrentVersion().name();
		Matcher matcher = Pattern.compile("^\\d+\\.\\d+").matcher(name);
		return matcher.find() ? matcher.group() : name;
	}

	public static List<VtPack> fetchPacks() throws IOException, InterruptedException {
		return fetchPacks(Kind.RESOURCE_PACKS);
	}

	/** How long a saved pack list is used before asking the site again. */
	private static final Duration LIST_MAX_AGE = Duration.ofHours(12);

	private static String listUrl(final Kind kind) {
		return BASE + "/assets/resources/json/" + siteVersion() + "/" + kind.list + ".json";
	}

	public static List<VtPack> fetchPacks(final Kind kind) throws IOException, InterruptedException {
		return fetchPacks(kind, false);
	}

	/**
	 * The site's pack list. It's saved on disk, so the picker opens straight away and still works offline.
	 *
	 * @param refresh true asks the site even if the saved list is recent
	 */
	public static List<VtPack> fetchPacks(final Kind kind, final boolean refresh) throws IOException, InterruptedException {
		return parsePacks(ListCache.get(listUrl(kind), LIST_MAX_AGE, refresh), kind);
	}

	/** The list as saved the last time it was fetched, or null. Never goes online. */
	public static @Nullable List<VtPack> savedPacks(final Kind kind) {
		String body = ListCache.saved(listUrl(kind));
		try {
			return body == null ? null : parsePacks(body, kind);
		} catch (RuntimeException e) {
			return null;
		}
	}

	/** Whether the last list for this kind was an old saved copy because the site couldn't be reached. */
	public static boolean listIsStale(final Kind kind) {
		return ListCache.wasStale(listUrl(kind));
	}

	/** Reads the site's category file (rpcategories.json and friends) into a flat list of packs. */
	public static List<VtPack> parsePacks(final String body, final Kind kind) {
		List<VtPack> packs = new ArrayList<>();
		collect(JsonParser.parseString(body).getAsJsonObject().getAsJsonArray("categories"), "", "", null, kind, packs);
		return packs;
	}

	/** The file inside a combined Vanilla Tweaks zip that lists the tweaks it was built from. */
	private static final String SELECTED_PACKS = "Selected Packs.txt";

	/**
	 * The ids of the tweaks inside a combined zip downloaded from the Vanilla Tweaks website, or an empty list if the file
	 * isn't one (or holds a single tweak). TweakSwitch's own one-tweak downloads have no such list.
	 */
	public static List<String> combinedPackIds(final Path zip) {
		if (!Files.isRegularFile(zip) || !zip.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".zip")) {
			return List.of();
		}
		try (FileSystem fs = FileSystems.newFileSystem(zip)) {
			Path list = fs.getPath(SELECTED_PACKS);
			if (!Files.exists(list)) {
				return List.of();
			}
			List<String> ids = parseSelectedPacks(Files.readString(list));
			return ids.size() >= 2 ? ids : List.of();
		} catch (Exception e) {
			return List.of();
		}
	}

	/**
	 * Reads "Selected Packs.txt": a few header lines, then one indented pack id per line after "Packs:". Older zips put a
	 * category name with a colon above each group; those lines are skipped.
	 */
	public static List<String> parseSelectedPacks(final String text) {
		List<String> ids = new ArrayList<>();
		boolean inPacks = false;
		for (String line : text.split("\\R")) {
			String trimmed = line.strip();
			if (!inPacks) {
				inPacks = trimmed.equalsIgnoreCase("Packs:");
				continue;
			}
			if (!trimmed.isEmpty() && !trimmed.endsWith(":") && !ids.contains(trimmed)) {
				ids.add(trimmed);
			}
		}
		return ids;
	}

	/** @param parentWarning the site's warning on the nearest enclosing category, e.g. that packs need OptiFine-like mods */
	private static void collect(
		final JsonArray categories, final String parentPath, final String parentLabel, final @Nullable String parentWarning, final Kind kind, final List<VtPack> out
	) {
		for (JsonElement element : categories) {
			JsonObject category = element.getAsJsonObject();
			String name = category.get("category").getAsString();
			String path = parentPath.isEmpty() ? slug(name) : parentPath + "." + slug(name);
			String label = parentLabel.isEmpty() ? name : parentLabel + " › " + name;
			String warning = category.has("warning") && category.getAsJsonObject("warning").has("text")
				? stripHtml(category.getAsJsonObject("warning").get("text").getAsString())
				: parentWarning;
			if (category.has("packs")) {
				for (JsonElement packElement : category.getAsJsonArray("packs")) {
					JsonObject pack = packElement.getAsJsonObject();
					List<String> incompatible = new ArrayList<>();
					if (pack.has("incompatible")) {
						pack.getAsJsonArray("incompatible").forEach(id -> incompatible.add(id.getAsString()));
					}
					out.add(new VtPack(
						pack.get("name").getAsString(),
						pack.get("display").getAsString(),
						pack.has("description") ? stripHtml(pack.get("description").getAsString()) : "",
						path,
						label,
						incompatible,
						pack.has("previewExtension") ? pack.get("previewExtension").getAsString() : null,
						warning,
						kind
					));
				}
			}
			if (category.has("categories")) {
				collect(category.getAsJsonArray("categories"), path, label, warning, kind, out);
			}
		}
	}

	/** Matches the site's category ids: lower case, every other character becomes a dash ("LGBTQ+ Pride" → "lgbtq--pride"). */
	private static String slug(final String name) {
		return name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "-");
	}

	private static String stripHtml(final String html) {
		return html.replaceAll("(?i)<br\\s*/?>", "\n").replaceAll("<[^>]*>", "").replace("&amp;", "&").replace("&nbsp;", " ").trim();
	}

	/** The small square icon the website shows on each pack's tile. */
	public static String iconUrl(final VtPack pack) {
		return iconUrl(pack.kind(), pack.id());
	}

	public static String iconUrl(final String packId) {
		return iconUrl(Kind.RESOURCE_PACKS, packId);
	}

	private static String iconUrl(final Kind kind, final String packId) {
		return BASE + "/assets/resources/icons/" + kind.assets + "/" + siteVersion() + "/" + path(packId) + ".png";
	}

	/** The picture the website shows when you hover a pack; data packs have none (the site links a video instead). */
	public static @Nullable String previewUrl(final VtPack pack) {
		if (pack.kind() == Kind.DATA_PACKS) {
			return null;
		}
		return previewUrl(pack.kind(), pack.id(), pack.previewExtension() != null ? pack.previewExtension() : "png");
	}

	public static String previewUrl(final String packId, final String extension) {
		return previewUrl(Kind.RESOURCE_PACKS, packId, extension);
	}

	private static String previewUrl(final Kind kind, final String packId, final String extension) {
		return BASE + "/assets/resources/previews/" + kind.assets + "/" + siteVersion() + "/" + path(packId) + "." + extension;
	}

	/** Data pack ids have spaces ("armor statues"), which go in a URL path as %20, not +. */
	private static String path(final String packId) {
		return URLEncoder.encode(packId, StandardCharsets.UTF_8).replace("+", "%20");
	}

	/** Downloads one pack into {@code targetDir} and returns the saved file. */
	public static Path download(final VtPack pack, final Path targetDir) throws IOException, InterruptedException {
		JsonObject packs = new JsonObject();
		JsonArray ids = new JsonArray();
		ids.add(pack.id());
		packs.add(pack.categoryPath(), ids);
		String form = "packs=" + URLEncoder.encode(packs.toString(), StandardCharsets.UTF_8) + "&version=" + URLEncoder.encode(siteVersion(), StandardCharsets.UTF_8);
		String body = WebClient.postForm(URI.create(BASE + "/assets/server/" + pack.kind().zipper + ".php"), form);

		JsonObject result = JsonParser.parseString(body).getAsJsonObject();
		if (!"success".equals(result.has("status") ? result.get("status").getAsString() : null) || !result.has("link")) {
			throw new IOException("Vanilla Tweaks refused " + pack.id() + ": " + (result.has("message") ? result.get("message").getAsString() : body));
		}

		Path temp = Files.createTempFile("tweakswitch-", ".zip");
		try {
			WebClient.download(URI.create(BASE + result.get("link").getAsString()), temp);
			if (pack.kind() == Kind.DATA_PACKS) {
				// Data packs come wrapped: a zip holding the real pack zip
				unwrap(temp);
			}
			setDescription(temp, pack.description());
			Files.createDirectories(targetDir);
			Path target = targetDir.resolve(pack.fileName());
			Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
			return target;
		} finally {
			Files.deleteIfExists(temp);
		}
	}

	/** The listed pack a downloaded file came from: by the id saved when it was downloaded, or else by its file name. */
	public static @Nullable VtPack find(final Collection<VtPack> packs, final PackIndex.@Nullable Entry entry, final String fileName) {
		for (VtPack pack : packs) {
			if (entry != null && pack.id().equals(entry.id()) || pack.fileName().equals(fileName)) {
				return pack;
			}
		}
		return null;
	}

	/** Whether a file in the TweakSwitch folder is a Vanilla Tweaks download. */
	public static boolean isDownload(final PackIndex.@Nullable Entry entry, final String fileName) {
		return entry != null ? PackIndex.VANILLA_TWEAKS.equals(entry.source()) : fileName.startsWith(FILE_PREFIX);
	}

	/**
	 * Whether a downloaded pack was built before this Minecraft version. Vanilla Tweaks packs have no version numbers, but
	 * each says the newest resource format it supports, and the site raises that for every Minecraft it adds.
	 */
	public static boolean isOutdated(final Path zip) {
		try (FileSystem fs = FileSystems.newFileSystem(zip)) {
			JsonObject meta = JsonParser.parseString(Files.readString(fs.getPath("pack.mcmeta"))).getAsJsonObject();
			int newest = newestFormat(meta.getAsJsonObject("pack"));
			return newest >= 0 && newest < SharedConstants.getCurrentVersion().packVersion(PackType.CLIENT_RESOURCES).major();
		} catch (Exception e) {
			// A damaged zip has its own message and re-download button
			return false;
		}
	}

	/**
	 * The newest resource format a pack.mcmeta's "pack" section supports, without its minor part, or -1 if it doesn't say.
	 * "max_format" is a number or [major, minor]; packs from before it have "supported_formats" or only "pack_format".
	 */
	static int newestFormat(final JsonObject pack) {
		if (pack.has("max_format")) {
			JsonElement max = pack.get("max_format");
			return max.isJsonArray() ? max.getAsJsonArray().get(0).getAsInt() : max.getAsInt();
		}
		if (pack.has("supported_formats")) {
			JsonElement supported = pack.get("supported_formats");
			if (supported.isJsonObject()) {
				return supported.getAsJsonObject().get("max_inclusive").getAsInt();
			}
			return supported.isJsonArray() ? supported.getAsJsonArray().get(supported.getAsJsonArray().size() - 1).getAsInt() : supported.getAsInt();
		}
		return pack.has("pack_format") ? pack.get("pack_format").getAsInt() : -1;
	}

	/** Replaces the zip with the first zip inside it. */
	private static void unwrap(final Path zip) throws IOException {
		Path inner = Files.createTempFile("tweakswitch-", ".zip");
		try {
			try (FileSystem fs = FileSystems.newFileSystem(zip); java.util.stream.Stream<Path> files = Files.walk(fs.getPath("/"))) {
				Path packZip = files.filter(file -> file.getFileName() != null && file.getFileName().toString().endsWith(".zip")).findFirst()
					.orElseThrow(() -> new IOException("No data pack inside the Vanilla Tweaks download"));
				Files.copy(packZip, inner, StandardCopyOption.REPLACE_EXISTING);
			}
			Files.move(inner, zip, StandardCopyOption.REPLACE_EXISTING);
		} finally {
			Files.deleteIfExists(inner);
		}
	}

	/** Kept at the end of every downloaded pack's description, so the packs always say where they came from. */
	public static final String CREDIT = "Vanilla Tweaks \u00b7 vanillatweaks.net";

	/** The description a downloaded pack gets: the tweak's own, then the Vanilla Tweaks credit. */
	public static String describe(final String packDescription) {
		String own = packDescription.strip();
		return own.isEmpty() ? CREDIT : own + "\n" + CREDIT;
	}

	/**
	 * Every download says "Vanilla Tweaks 26.1 - 26.3"; swap in the pack's own description so the switch tooltip is useful,
	 * and keep the Vanilla Tweaks credit after it.
	 */
	private static void setDescription(final Path zip, final String packDescription) throws IOException {
		String description = describe(packDescription);
		try (FileSystem fs = FileSystems.newFileSystem(zip)) {
			Path mcmeta = fs.getPath("pack.mcmeta");
			if (!Files.exists(mcmeta)) {
				return;
			}
			JsonObject meta = JsonParser.parseString(Files.readString(mcmeta)).getAsJsonObject();
			if (meta.has("pack")) {
				meta.getAsJsonObject("pack").addProperty("description", description);
				Files.writeString(mcmeta, GSON.toJson(meta));
			}
		}
	}
}
