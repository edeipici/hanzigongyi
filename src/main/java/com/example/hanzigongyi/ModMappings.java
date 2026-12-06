package com.example.hanzigongyi;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * 集中管理所有静态数据映射，供 ModItems / 配方注册等逻辑读取。
 */
public final class ModMappings {

	/** 原版物品 ID → 中文名称（来自 items.json） */
	public static final Map<String, String> VANILLA_TO_HANZI = new LinkedHashMap<>();

	/** ids_database.json 的原始内容，供后续逻辑使用 */
	public static JsonObject IDS_DATABASE = new JsonObject();

	/**
	 * 需要注册的汉字码点：
	 * 以 VANILLA_TO_HANZI 中文名称中出现的汉字为种子，
	 * 沿 IDS 分解关系递归展开收集所有出现的汉字，去重升序。
	 */
	private static final Set<Integer> HANZI_CODEPOINTS = new LinkedHashSet<>();

	private ModMappings() {
	}

	/** 加载全部映射数据（幂等，可重复调用） */
	public static void initialize() {
		loadIdsDatabase();      // 先加载 ids_database，因为递归展开依赖它
		loadItems();            // 原版物品 → 中文名称，作为码点收集的种子
		buildHanziCodepoints(); // 从种子出发递归收集汉字码点
	}

	private static void loadIdsDatabase() {
		JsonObject raw = readJson("/ids_database.json");
		IDS_DATABASE = new JsonObject();
		raw.entrySet().forEach(entry -> {
			String key = entry.getKey();
			String rawValue = entry.getValue().getAsString();

			String cleaned;
			if (hasDigit(rawValue)) {
				// 值中含数字序号（占位符，不是真实部件），无法拆分，退化为键名自身。
				// 这样该条目在 buildHanziCodepoints 展开时不会引入任何伪部件。
				cleaned = key;
			} else {
				// 在加载阶段剔除 ASCII 与 IDC，只保留纯部件码点
				cleaned = rawValue.codePoints()
						.filter(cp -> !isAscii(cp))
						.filter(cp -> !isIdc(cp))
						.collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append)
						.toString();
			}
			IDS_DATABASE.addProperty(key, cleaned);
		});
	}

	/** 是否含有数字序号，用于识别带序号的 IDS 值。 */
	private static boolean hasDigit(String s) {
		return s.codePoints().anyMatch(cp -> cp >= 0x2460 && cp <= 0x2472);
	}

	/** ASCII 字符：U+0000..U+007F。 */
	private static boolean isAscii(int cp) {
		return cp >= 0x0000 && cp <= 0x007F;
	}

	/** IDC（Ideographic Description Characters）：U+2FF0..U+2FFF，以及扩展 U+31EF。 */
	private static boolean isIdc(int cp) {
		return (cp >= 0x2FF0 && cp <= 0x2FFF) || cp == 0x31EF;
	}

	private static void loadItems() {
		JsonObject root = readJson("/items.json");
		root.entrySet().forEach(entry ->
				VANILLA_TO_HANZI.put(entry.getKey(), entry.getValue().getAsString())
		);
	}

	private static void buildHanziCodepoints() {
		HANZI_CODEPOINTS.clear();

		Set<Integer> visited = new HashSet<>();
		Deque<Integer> queue = new ArrayDeque<>();

		// 种子：所有原版物品中文名称中出现的字
		for (String name : VANILLA_TO_HANZI.values()) {
			if (name == null) {
				continue;
			}
			name.codePoints()
					.forEach(cp -> {
						if (visited.add(cp)) {
							queue.add(cp);
						}
					});
		}

		// 递归展开：每个汉字 → 其 IDS 分解中出现的汉字 → 继续展开，直到收敛
		while (!queue.isEmpty()) {
			int cp = queue.poll();
			String hanzi = new String(Character.toChars(cp));
			if (!IDS_DATABASE.has(hanzi)) {
				continue;
			}
			IDS_DATABASE.get(hanzi).getAsString().codePoints()
					.forEach(child -> {
						if (visited.add(child)) {
							queue.add(child);
						}
					});
		}

		// 去重升序写入结果集
		visited.stream().sorted().forEach(HANZI_CODEPOINTS::add);
	}

	/** 供 ModItems 注册使用：去重且升序的汉字码点 */
	public static Set<Integer> getHanziCodepoints() {
		return HANZI_CODEPOINTS;
	}

	private static JsonObject readJson(String path) {
		try (InputStream in = ModMappings.class.getResourceAsStream(path)) {
			if (in == null) {
				throw new IllegalStateException("找不到 " + path);
			}
			return JsonParser
					.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
					.getAsJsonObject();
		} catch (Exception e) {
			throw new RuntimeException("读取 " + path + " 失败", e);
		}
	}
}