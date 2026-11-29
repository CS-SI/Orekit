package org.orekit.estimation.iod;

import org.hipparchus.geometry.euclidean.threed.Vector3D;
import org.hipparchus.util.Pair;

/**
 * Range guess using common-perpendicular starters.
 * This corresponds to Gooding's second restart method.
 */
public class CommonPerpendicularRangeGuess implements IodGoodingRangeGuess {

    @Override
    public Pair<Double, Double> getRangeGuess(final Vector3D observer1,
                                              final Vector3D observer2,
                                              final Vector3D observer3,
                                              final Vector3D lineOfSight1,
                                              final Vector3D lineOfSight2,
                                              final Vector3D lineOfSight3) {
        final Vector3D R13 = observer3.subtract(observer1);
        final double D1 = R13.dotProduct(lineOfSight1);
        final double D3 = R13.dotProduct(lineOfSight3);
        final double D2 = lineOfSight1.dotProduct(lineOfSight3);
        final double D4 = 1. - D2 * D2;
        final double rho1 = (D1 - D3 * D2) / D4;
        final double rho3 = (D1 * D2 - D3) / D4;
        return new Pair<>(rho1, rho3);
    }
}