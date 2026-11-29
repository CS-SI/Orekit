package org.orekit.estimation.iod;

import org.hipparchus.geometry.euclidean.threed.Vector3D;
import org.hipparchus.util.Pair;

/**
 * Interface for providing initial range guesses for the Gooding IOD algorithm.
 */
public interface IodGoodingRangeGuess {

    /**
     * Compute initial range guesses for rho1 and rho3.
     *
     * @param observer1    observer position 1
     * @param observer2    observer position 2
     * @param observer3    observer position 3
     * @param lineOfSight1 line of sight 1
     * @param lineOfSight2 line of sight 2
     * @param lineOfSight3 line of sight 3
     * @return pair containing (rho1, rho3) initial guesses in meters
     */
    Pair<Double, Double> getRangeGuess(Vector3D observer1,
                                       Vector3D observer2,
                                       Vector3D observer3,
                                       Vector3D lineOfSight1,
                                       Vector3D lineOfSight2,
                                       Vector3D lineOfSight3);
}