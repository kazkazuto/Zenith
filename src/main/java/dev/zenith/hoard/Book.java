package dev.zenith.hoard;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

final class Book
{
	Map<String, Integer> tree = new HashMap<>();
	Set<String> known = new HashSet<>();
	Set<String> feats = new HashSet<>();
	Set<String> tips = new HashSet<>();
	Map<String, Long> count = new HashMap<>();
	Map<String, Long> petXp = new HashMap<>();

	int tree(String id)
	{
		return tree.getOrDefault(id, 0);
	}

	long count(String key)
	{
		return count.getOrDefault(key, 0L);
	}

	int petLevel(String pet)
	{
		return petLevel(petXp.getOrDefault(pet, 0L));
	}

	static int petLevel(long xp)
	{
		return (int) Math.min(100, 1 + Math.floor(Math.pow(xp / 30.0, .55)));
	}

	float petProgress(String pet)
	{
		int level = petLevel(pet);
		if (level >= 100) return 1;
		double from = 30 * Math.pow(level - 1, 1 / .55);
		double to = 30 * Math.pow(level, 1 / .55);
		return (float) Math.clamp((petXp.getOrDefault(pet, 0L) - from) / (to - from), 0, 1);
	}
}
