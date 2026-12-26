package dev.zenith.testmode;

import java.util.function.Consumer;

record Test(String id, String group, String name, String look, Consumer<Script> body) {
   boolean yours() {
      return this.group.equals("Screens");
   }
}
