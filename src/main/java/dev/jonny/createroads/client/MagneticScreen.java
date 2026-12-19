package dev.jonny.createroads.client;

/** Magnetic actions for the Wand, Axe and Roller. Road construction opens the shared Hammer. */
final class MagneticScreen extends ConstructionScreen {
  private final MagneticTools.Tool tool;
  private final MagneticRoadEditor editor;

  MagneticScreen(MagneticTools.Tool tool, MagneticTools.Pick pick) {
    super(switch (tool) {
      case HAMMER -> throw new IllegalArgumentException("Use the shared Road Hammer editor");
      case WAND -> "ROAD WAND";
      case AXE -> "ROAD AXE";
      case ROLLER -> "PAINT ROLLER";
    });
    this.tool = tool;
    this.editor = new MagneticRoadEditor(this,tool,pick);
  }

  @Override protected String[] tabs() {
    return switch (tool) {
      case HAMMER -> super.tabs();
      case WAND -> new String[]{"Selection","Style"};
      case AXE -> new String[]{"Trim","Delete"};
      case ROLLER -> new String[]{"Markings"};
    };
  }

  @Override protected String summary() { return editor.summary(); }
  @Override protected void contents() { editor.contents(); }
  @Override protected void changed() { editor.changed(); }
  @Override protected void apply() { editor.apply(); }
  @Override protected void undo() { editor.undo(); }
  @Override public void onClose() { editor.close(); super.onClose(); }
}
