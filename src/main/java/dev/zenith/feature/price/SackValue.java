package dev.zenith.feature.price;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.function.ToDoubleFunction;

record SackValue(List<SackValue.Line> lines, double total, int unsold) {
   static SackValue of(Map<String, Integer> sacks, ToDoubleFunction<String> price) {
      List<SackValue.Line> lines = new ArrayList<>();
      int unsold = 0;

      for (Entry<String, Integer> item : sacks.entrySet()) {
         if (item.getValue() > 0) {
            double each = price.applyAsDouble(item.getKey());
            if (each > 0.0) {
               lines.add(new SackValue.Line(item.getKey(), item.getValue(), each));
            } else {
               lines.add(new SackValue.Line(item.getKey(), item.getValue(), 0));
               unsold++;
            }
         }
      }

      lines.sort(Comparator.comparingDouble(SackValue.Line::total).reversed().thenComparing(SackValue.Line::id));
      return new SackValue(lines, lines.stream().mapToDouble(SackValue.Line::total).sum(), unsold);
   }

   record Line(String id, int count, double each) {
      double total() {
         return this.each * this.count;
      }
   }
}
