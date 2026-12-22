"""
Marks UXO anomaly candidates: extremes that deviate from the running median by more than the threshold, one mark per
group of candidates closer than the minimum distance.

Runs inside GeoHammer: the source of `script_context` names the processed file and its value range;
`script_context.api()` reads and writes them.
"""

from typing import Dict

import numpy as np
import pandas as pd
from scipy.spatial import cKDTree
from scipy.signal import find_peaks

AMPLITUDE_COLUMN = "Marked_Anomaly_Amplitude"
AUTO_MARKED_COLUMN = "Auto-Marked"


def markExtremes(
    values: np.ndarray,
    threshold: float,
    window_width: int
) -> Dict[int, float]:
    """
    Return a dict mapping row index -> amplitude (signed deviation from window median)
    for samples that are equal to the min or max within their centered sliding window
    of size W and whose |value - window_median| exceeds 'threshold'.

    For each index i, the window is [i - W/2, i + W/2], with proper boundary handling.
    """
    W = int(window_width)
    if W <= 0:
        raise ValueError("window_width must be > 0")

    series = pd.Series(values, dtype=float)

    roll_median = series.rolling(W, center=True, min_periods=1).median()
    deviation = (series - roll_median).to_numpy()

    peaks_max, _ = find_peaks(series.fillna(-np.inf), distance=1, prominence=threshold)
    peaks_min, _ = find_peaks(-series.fillna(np.inf), distance=1, prominence=threshold)

    all_extrema = np.concatenate([peaks_max, peaks_min])
    mask = np.abs(deviation[all_extrema]) > threshold

    return {int(i): float(deviation[i]) for i in all_extrema[mask]}

def _latlon_to_webmercator(lat: np.ndarray, lon: np.ndarray) -> np.ndarray:
    """Convert WGS84 lat/lon (degrees) to Web Mercator X,Y (meters)."""
    R = 6378137.0
    lat = np.clip(lat, -85.05112878, 85.05112878)
    lat_rad = np.radians(lat)
    lon_rad = np.radians(lon)
    x = R * lon_rad
    y = R * np.log(np.tan(np.pi / 4.0 + lat_rad / 2.0))
    return np.column_stack((x, y))

def cluster_by_radius_2d(
        latitude: np.ndarray,
        longitude: np.ndarray,
        indices: Dict[int, float],
        radius: float,
) -> Dict[int, float]:
    """
    Cluster points in 2D (meters) using KD-tree + DFS.
    - latitude, longitude: coordinates of all rows
    - indices: mapping {row_index -> amplitude (signed deviation from window median)}
    - radius: clustering radius in meters (Web Mercator)
    Returns: {row_index -> amplitude (signed deviation from window median)} with one winner per group (max abs(amplitude)).
    """
    if not indices:
        return {}
    if radius < 0:
        raise ValueError("radius must be non-negative")

    index_list = np.array(sorted(indices.keys()), dtype=int)

    lat = latitude[index_list]
    lon = longitude[index_list]
    valid = np.isfinite(lat) & np.isfinite(lon)
    if not np.any(valid):
        return {}

    index_list = index_list[valid]
    lat = lat[valid]
    lon = lon[valid]
    vals = np.array([indices[i] for i in index_list], dtype=float)

    # Project to meters and build KD-tree
    pts = _latlon_to_webmercator(lat, lon)
    tree = cKDTree(pts)

    # Adjust radius for Mercator scale at mean latitude
    mean_lat = float(np.nanmedian(lat))
    scale = 1.0 / np.cos(np.deg2rad(mean_lat))
    radius_eff = radius * scale

    n = pts.shape[0]
    visited = np.zeros(n, dtype=bool)
    result: Dict[int, float] = {}

    # DFS over neighbor graph defined by radius
    for i in range(n):
        if visited[i]:
            continue
        queue = [i]
        visited[i] = True
        component = [i]

        while queue:
            u = queue.pop()
            for v in tree.query_ball_point(pts[u], r=radius_eff):
                if not visited[v]:
                    visited[v] = True
                    queue.append(v)
                    component.append(v)

        # pick the index with maximum absolute range
        comp_vals = vals[component]
        winner_local = component[int(np.argmax(np.abs(comp_vals)))]
        winner_row = int(index_list[winner_local])
        result[winner_row] = float(vals[winner_local])

    return result

def has_series(file, name):
    return name in [series.getName() for series in file.listSeries()]


def write_series(file, name, values):
    if has_series(file, name):
        file.getSeries(name).setValues(values, 0)
    else:
        file.createSeries(name, None, values)


def main():
    params = script_context.params()
    api = script_context.api()
    file = api.getFile(script_context.sources()[0].path())
    value_range = file.getValueRange()
    column = params.get("column")
    threshold = params.get("threshold")
    window = params.get("window")
    radius = params.get("radius")
    clear_marks = params.get("clear-marks")

    values = api.toNdArray(file.getSeries(column).getValues(value_range))
    latitude = api.toNdArray(file.getSeries(params.get("latitude-column")).getValues(value_range))
    longitude = api.toNdArray(file.getSeries(params.get("longitude-column")).getValues(value_range))
    row_count = len(values)

    index_to_range = markExtremes(values, threshold=threshold, window_width=window)
    clustered_map = cluster_by_radius_2d(latitude, longitude, index_to_range, radius=radius)
    print(f"Found anomalies after clustering: {len(clustered_map)} winners")

    amplitudes = np.full(row_count, np.nan)
    for row, amplitude in clustered_map.items():
        amplitudes[row] = amplitude

    current_marks = np.zeros(row_count, dtype=np.int8)
    current_marks[api.toNdArray(file.getMarks())] = 1
    new_marks = np.zeros(row_count, dtype=np.int8) if clear_marks else current_marks.copy()
    new_marks[list(clustered_map.keys())] = 1

    # auto-marked toggles where the script changed the marked state
    previous_auto_marked = np.zeros(row_count, dtype=np.int8)
    if has_series(file, AUTO_MARKED_COLUMN):
        auto_marked_values = file.getSeries(AUTO_MARKED_COLUMN).getValues(value_range)
        previous_auto_marked = np.nan_to_num(api.toNdArray(auto_marked_values)).astype(np.int8)
    auto_marked = current_marks ^ new_marks ^ previous_auto_marked

    write_series(file, AMPLITUDE_COLUMN, amplitudes)
    # marks are set after the series: the undo step of the series restores them
    write_series(file, AUTO_MARKED_COLUMN, auto_marked.astype(np.float64))
    file.removeMarks(np.flatnonzero(current_marks > new_marks).astype(np.int32))
    file.addMarks(np.flatnonzero(new_marks).astype(np.int32))


main()
