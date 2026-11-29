package com.example.hanzigongyi;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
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

	/** 需要注册的汉字码点：直接来自 IDS_DATABASE 的所有键，去重升序 */
	private static final Set<Integer> HANZI_CODEPOINTS = new LinkedHashSet<>();

	private ModMappings() {
	}

	/** 加载全部映射数据（幂等，可重复调用） */
	public static void initialize() {
		loadIdsDatabase();     // 先加载 ids_database，因为汉字码点来源于它
		loadItems();           // 原版物品 → 中文名称，供配方使用
		buildHanziCodepoints(); // 从 IDS_DATABASE 键中生成码点集合
	}

	private static void loadIdsDatabase() {
		JsonObject raw = readJson("/ids_database.json");
		IDS_DATABASE = new JsonObject();
		raw.entrySet().forEach(entry -> {
			// 在加载阶段剔除 ASCII 与 IDC，只保留纯部件码点
			String cleaned = entry.getValue().getAsString().codePoints()
					.filter(cp -> !isAscii(cp))
					.filter(cp -> !isIdc(cp))
					.collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append)
					.toString();
			IDS_DATABASE.addProperty(entry.getKey(), cleaned);
		});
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
		IDS_DATABASE.keySet().stream()
				.flatMapToInt(String::codePoints)
				// 键本身应为汉字字符；这里保留 HAN 过滤作保险，若确定无杂质可删掉这一行
//				.filter(cp -> Character.UnicodeScript.of(cp) == Character.UnicodeScript.HAN)
				.sorted()
				.forEach(HANZI_CODEPOINTS::add);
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