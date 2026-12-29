package dev.zenith.core;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds slurs, also when they're spelled with numbers, accents, look-alike letters, gaps, color codes or backwards.
 * tools/slurs.js on the servers does the same: change both, then run tools/slurs.test.mjs.
 */
public final class Slurs {
	/** The lists are turned thirteen letters round, so nobody has to read them here. */
	private static final Pattern BAD = Pattern.compile(turn("^(?!f+a+v+t{2,}r+e+(f|r+q|v+a+t(y+l)?|r+e+f?)?$).*a+v+t{2,}(r+e|n+)|^a+v+t{2,}(e|h+u|b+)|^a+v+t+y+r+g|^a+v+t+f?$|^a+k*t{2,}(r*e|n+)|^s+t{2,}[bv]*g|^s+n+t+f?$|^s+n+t{2,}l|s+n+t{2,}[bv]+g|^x+v+x+r+f?$|^f+c+v+p+f?$|^p+u+v+a+x+(f|l)?$|^t+b{2,}x+f?$|^p+b{2,}a+f?$|^g+e+n+a{2,}(l|v+r+)f?$|^g+e+b{2,}a+f?$|^o+r+n+a+r+e+f?$|j+r+g+o+n+p+x|^c+n+x+v+f?$|^q+l+x+r+f?$|e+r+g+n+e+q([^n]|$)|^x+n+s{1,}v+e|e+n+t+u+r+n+q|g+b+j+r+y+u+r+n+q|^w+v+t+n+o+b+|^f+u+r+z+n+y+r+f?$|m+v+c+r+e+u+r+n+q|p+u+v+a+t+p+u+b+a+t|^t+b+y+v+j+b+t|^a+r+t+r+e+f?$|^a+r+t+e+b+(f|v+q+f?)?$|^a+r+t+e+r+f?$|o+b+h+t+a+b+h+y+r|^z+n+e+v+p+b+a|^x+n+a+n+x+r+a?$|^p+m+n+e+a+h+p+u|c+n+w+r{2,}g|^q+n+e+x+v+r+f?$|^p+u+v+a+n+z+[nr]+a$|^u+r{2,}o+f?$|^l+v+q+f?$|^q+n+t+b+f?$|^u+b+z+b+f?$|^x*a+t+(r*e+|n+[eu]*|h+u+)[fm]*$|^x*a+(v+|l+|r{2,})t+u*n+u*[efm]*$|^x*a+(v+|l+|r+)t{2,}(n+|r+e|h+u|m+)|^a+(v+|l+|r+)t{2,}f*$|^a+v+o{2,}(n+u*|r+e+)[fm]*$|^a+v+(x{2,}|p{2,})(n+|r+e+)[fm]*$|^a+v+t+e+(n+|b+)[fm]*$|^(j+|m+)v+t{2,}(r+e|n+)|^p+u+v+t{2,}n+|^s+[nr]*t+[nrvbh]*g+[fm]*$|^s+n+t+[fm]*$|^s+n+t{2,}[fml]*$|^(y+v+o+|s+h+p+x*|q+h+z+o*)?g+n+e+q+([fm]+|r+q+|b+)?$|^e+r*g+[nr]*e+q+([fm]+|r+q+|v+f+u+|b+)?$|^e+r+g+n+e+g+(r+q+|f+)?$|^g+e+n+a+(l+|v+r+)[fm]*$|^g+e+b{2,}a+(r+e+|v+r+)[fm]*$|^p+u+(v+|l+)a+(x+|p+|d+)[fml]*$|^t+l+c+b+[fm]*$|^j+b(t+|c)[fm]?$|^w+n+c+[fm]*$|^f+d+h+n+j+f*$|^p+h+e+l+z+h+a+p+u|^f+c+v+p*x+[fm]*$|^x+l+x+r+[fm]*$|^y+r+f+o+b+[fm]*$|^z+h+m{2,}v+r|^z+h+q+f+y+v+z+r|^f+c+n+m+$|^f+c+n+f+g+v+p+f*$|^v+a+w+h+a+f*$|^w+r{2,}g+[fm]*$|^s+h+q+t+r+c+n+p+x"));
	/** Plain enough to look for across several words, or backwards. */
	private static final Pattern HARD = Pattern.compile(turn("^(a+v+t{2,}(r+e|n+)|s+n+t{2,}[bv]+g|e+r+g+n+e+q([^n]|$)|j+r+g+o+n+p+x|c+b+e+p+u+z+b+a+x+r+l|w+h+a+t+y+r+o+h+a{2,}|f+n+a+q+z+b+a+x+r+l|p+u+v+a+t+p+u+b+a+t|g+b+j+r+y+u+r+n+q|p+n+z+r+y+w+b+p+x+r+l)"));
	/** With letters put in between: "." is one extra letter, however often it is repeated; "_" is up to two different ones. */
	private static final Pattern NEAR = near(turn("^a+.?(v+|l+).?t+.?(t+.?)?n+[uemf]*$|^a+_(v+|l+)_t+_t+_n+[uemf]*$|^a+_(v+|l+)_t+_t+_r+.?e+[emf]*$|^s+_n+_t+_t+_(b+|v+)_g+[emf]*$|^e+.?r+.?g+.?n+.?e+.?q+(f+|r+q+)?$|^(?!g+l+e+)g+.?e+.?n+.?a+.?a+.?(l+|v+r+)f*$|^p+.?u+.?v+.?a+.?x+f*$|^x+.?v+.?x+.?r+f+$"));
	/** A letter three times in a row. */
	private static final Pattern LONG = Pattern.compile("(.)\\1\\1");
	/** Whole words written backwards. */
	private static final Pattern BACK = Pattern.compile(turn("^(a+v+t{2,}(r+e+|n+)f*|s+n+t{2,}[bv]+g+f*|e+r+g+n+e+q+(r+q+|f+)?)$"));
	/** Amounts, like 600k: never read as letters on their own. */
	private static final Pattern NUMBER = Pattern.compile("^[^\\p{L}0-9]*[0-9][0-9.,:/+-]*[0-9][.,]?[a-z]?[^\\p{L}0-9]*$");
	/** Half hidden behind stars. */
	private static final Pattern MASKED = Pattern.compile(turn("^a[vk1!*][t*]{2,}([r3*]e|[n@4*])f?$|^s[n@4*][t*]{2,}[bv0*]gf?$|^a[vk1!*][t*]+[n@4][fm]?$|^s[*]t[fm]?$|^e[r3*]g[n@4*]e[*q](r?q|f)?$"));
	private static final Pattern DIGIT = Pattern.compile("[0-9]"), RUN = Pattern.compile("(.)\\1{3,}");
	private static final Pattern GAP = Pattern.compile("[ \\t\\n\\r\\f\\u000b\\u0085\\u00a0\\u1680\\u2000-\\u200a\\u2028\\u2029\\u202f\\u205f\\u3000\\u2800\\u3164\\u115f\\u1160\\uffa0]+");
	private static final Pattern COLOR = Pattern.compile("[&\u00a7]?#[0-9a-f]{6}|[&\u00a7][0-9a-fk-orx]");
	private static final String LIKE = "0134578@$!|9\u0430\u0435\u043e\u0440\u0441\u0456\u043a\u0445\u0443\u0432\u043d\u0442\u043c\u043f\u0433\u0438\u03b1\u03b2\u03b5\u03b7\u03b9\u03ba\u03bd\u03bf\u03c1\u03c4\u03c5\u03c7\u03b3\u03c3\u03bb\u1d00\u0299\u1d04\u1d05\u1d07\ua730\u0262\u029c\u026a\u1d0a\u1d0b\u029f\u1d0d\u0274\u1d0f\u1d18\u0280\ua731\u1d1b\u1d1c\u1d20\u1d21\u028f\u1d22\u0131\u0142\u00f8\u0111\u0127\u014b\u00e6\u00df\u0261\u0269\u00a9\u00ae\u20ac\u00a3\u00a5\u00a2\u00a1\u01dd\u0279\u0250\u026f\u0265\u0287\u029e\u028d\u028e\u0183\u1d09\u0254\u025f\u027e";
	private static final String REAL = "oieastbasiigaeopcikxybhtmnrnabenikvoptyxyslabcdefghijklmnoprstuvwyzilodhnabgicreiycieramhtkwygicfj";

	private Slurs() {
	}

	private record Word(int from, int to, String raw) {
	}

	public static boolean in(String text) {
		if (text == null || text.isBlank()) return false;
		for (boolean b : flagged(words(text))) if (b) return true;
		return false;
	}

	/** The text with every slur taken out, or the same text when there is none. */
	public static String clean(String text) {
		if (text == null || text.isBlank()) return text;
		String was = text;
		for (int turn = 0; turn < 8; turn++) {
			List<Word> words = words(text);
			boolean[] bad = flagged(words);
			StringBuilder out = new StringBuilder();
			boolean any = false;
			for (int i = 0; i < bad.length; i++) {
				if (bad[i]) any = true;
				else out.append(out.isEmpty() ? "" : " ").append(text, words.get(i).from, words.get(i).to);
			}
			if (!any) return turn == 0 ? was : text;
			text = out.toString();
		}
		return "";
	}

	private static List<Word> words(String text) {
		List<Word> out = new ArrayList<>();
		Matcher m = GAP.matcher(text);
		int at = 0;
		while (m.find()) {
			if (m.start() > at) out.add(new Word(at, m.start(), text.substring(at, m.start())));
			at = m.end();
		}
		if (at < text.length()) out.add(new Word(at, text.length(), text.substring(at)));
		return out;
	}

	private static boolean[] flagged(List<Word> words) {
		int n = words.size();
		boolean[] bad = new boolean[n];
		for (int colors = 0; colors < 2; colors++) {
			String[] raw = new String[n];
			boolean differs = false;
			for (int i = 0; i < n; i++) {
				String w = words.get(i).raw.toLowerCase(Locale.ROOT).replaceAll("\u00a7.", "");
				raw[i] = colors == 0 ? w : COLOR.matcher(w).replaceAll("");
				differs |= !raw[i].equals(w);
			}
			if (colors == 1 && !differs) break;
			for (int kind = 0; kind < 3; kind++) look(raw, kind, bad);
		}
		return bad;
	}

	private static void look(String[] raw, int kind, boolean[] bad) {
		int n = raw.length;
		String[] w = new String[n];
		for (int i = 0; i < n; i++) {
			w[i] = letters(raw[i], kind);
			if (NUMBER.matcher(raw[i]).find()) continue;
			if (one(w[i], kind) || MASKED.matcher(raw[i]).find()) bad[i] = true;
			else if (kind < 2) for (String part : raw[i].split("[^\\p{L}\\p{N}\\p{M}@$!|*]+")) if (!NUMBER.matcher(part).find() && one(letters(part, kind), kind)) bad[i] = true;
		}
		// "a b cd" is read as one word as well.
		for (int i = 0; i < n; ) {
			int end = i;
			StringBuilder all = new StringBuilder();
			while (end < n && w[end].length() <= 2) all.append(w[end++]);
			if (end > i + 1 && one(all.toString(), kind)) for (int k = i; k < end; k++) bad[k] = true;
			i = Math.max(end, i + 1);
		}
		for (int i = 0; i < n; i++) {
			if (w[i].isEmpty() || HARD.matcher(w[i]).find()) continue;
			StringBuilder all = new StringBuilder(w[i]);
			boolean plain = kind == 0 && !DIGIT.matcher(raw[i]).find();
			for (int end = i + 1; end < n && all.length() < 16; end++) {
				all.append(w[end]);
				plain &= !DIGIT.matcher(raw[end]).find();
				if (!HARD.matcher(all).find() && !(plain && LONG.matcher(all).find() && NEAR.matcher(all).find())) continue;
				for (int k = i; k <= end; k++) bad[k] = true;
				break;
			}
		}
	}

	private static boolean one(String w, int kind) {
		if (w.length() < 3) return false;
		if (NEAR.matcher(w).find()) return true;
		if (kind == 2) return HARD.matcher(w).find();
		if (BAD.matcher(w).find()) return true;
		String back = new StringBuilder(w).reverse().toString();
		return BACK.matcher(back).find() || BACK.matcher(back.replace('u', 'n')).find();
	}

	/** Only the letters, look-alikes included. Some stand for two: kind 1 reads 6 and q as g and 1 as l, kind 2 l and j as i. */
	private static String letters(String word, int kind) {
		StringBuilder out = new StringBuilder();
		boolean faq = word.matches("[^\\p{L}]*faqs?[^\\p{L}]*");
		Normalizer.normalize(word.replace("/\\/", "n").replace("|\\|", "n"), Normalizer.Form.NFKD).toLowerCase(Locale.ROOT).codePoints().forEach(c -> {
			if (c >= 0x1F1E6 && c <= 0x1F1FF) c = 'a' + c - 0x1F1E6;
			else if (c >= 0x1F150 && c <= 0x1F169) c = 'a' + c - 0x1F150;
			else if (c >= 0x1F170 && c <= 0x1F189) c = 'a' + c - 0x1F170;
			else if (c == '6') c = kind == 0 ? 'b' : 'g';
			else if (c == '1' && kind == 1) c = 'l';
			else if (c == 'q' && kind > 0 && !faq) c = 'g';
			else if (c < 0x10000 && LIKE.indexOf(c) >= 0) c = REAL.charAt(LIKE.indexOf(c));
			if (kind == 2 && (c == 'l' || c == 'j')) c = 'i';
			if (c >= 'a' && c <= 'z') out.append((char) c);
		});
		// Longer runs say nothing more, and would only make the lists slow.
		return RUN.matcher(kind == 0 ? out : out.toString().replace("ph", "f")).replaceAll("$1$1$1");
	}

	private static Pattern near(String list) {
		StringBuilder out = new StringBuilder();
		int gaps = 0;
		for (int i = 0; i < list.length(); i++) {
			char c = list.charAt(i);
			if (c != '.' && c != '_') {
				out.append(c);
				continue;
			}
			if (c == '.') i++;
			for (int k = c == '_' ? 2 : 1; k > 0; k--) out.append("(?:(?<g").append(++gaps).append(">.)\\k<g").append(gaps).append(">*)?");
		}
		return Pattern.compile(out.toString());
	}

	private static String turn(String s) {
		StringBuilder out = new StringBuilder();
		for (char c : s.toCharArray()) out.append(c >= 'a' && c <= 'z' ? (char) ((c - 'a' + 13) % 26 + 'a') : c);
		return out.toString();
	}

	/** One text per line in, its cleaned form out: how tools/slurs.test.mjs compares this with the servers' copy. */
	public static void main(String[] args) throws Exception {
		for (String line : java.nio.file.Files.readAllLines(java.nio.file.Path.of(args[0])))
			new java.io.PrintStream(System.out, true, "UTF-8").println(clean(line));
	}
}
