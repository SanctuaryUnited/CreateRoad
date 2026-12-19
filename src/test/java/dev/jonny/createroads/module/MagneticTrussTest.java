package dev.jonny.createroads.module;

import static org.junit.jupiter.api.Assertions.*;

import dev.jonny.createroads.math.MagneticSpline.Frame;
import dev.jonny.createroads.math.V3;
import org.junit.jupiter.api.Test;

class MagneticTrussTest {
  @Test
  void verticalHangersStayBeyondTheGuardrailOnBothSidesOfAnUprightBank() {
    double bank = Math.sqrt(.5);
    var origin = new V3(0,0,0);
    var vertical = new V3(0,1,0);
    var frame = new Frame(origin,new V3(0,0,1),new V3(bank,bank,0),new V3(-bank,bank,0),0);
    MagneticTruss.Survey ceiling = (p,d,range) -> d.equals(vertical)
        ? new MagneticTruss.Hit(new V3(p.x(),12,p.z()),vertical.mul(-1)) : null;
    for (int side : new int[]{-1,1}) {
      var support = MagneticTruss.mount(ceiling,frame,4,side,1.3,24,
          MagneticTruss.Mode.OVERHEAD_ONLY,0x465666).orElseThrow();
      var p = support.start();
      double rise = (.65 - p.dot(frame.up()))/frame.up().y();
      var atRailHeight = p.add(vertical.mul(rise));
      assertTrue(atRailHeight.dot(frame.right())*side >= 4.35);
      assertEquals(12,support.face().position().y());
    }
  }
}
