package com.attendra.uitm.helpers;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;
import com.attendra.uitm.BuildConfig;
import com.attendra.uitm.R;
import com.attendra.uitm.util.Formats;
import com.google.firebase.database.DataSnapshot;
import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONObject;
import org.osmdroid.config.Configuration;
import org.osmdroid.config.IConfigurationProvider;
import org.osmdroid.events.MapEventsReceiver;
import org.osmdroid.tileprovider.tilesource.TileSourceFactory;
import org.osmdroid.util.BoundingBox;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.CustomZoomButtonsController;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.CopyrightOverlay;
import org.osmdroid.views.overlay.MapEventsOverlay;
import org.osmdroid.views.overlay.Marker;
import org.osmdroid.views.overlay.Polygon;
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider;
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay;

/**
 * The OpenStreetMap maps (osmdroid): setup (OsmSetup), marker dots (MapIcons), the venue pin map (VenuePinMap), the Live Monitor map (LiveCheckInMap, CheckInPoint) and the place search (PhotonSearch, PlaceResult, PlaceSuggestionAdapter).
 */
public final class MapHelper {

    private MapHelper() {
    }

    // ============================================================
    // SECTION: OsmSetup (was map/OsmSetup.java)
    // ============================================================

    /** One place for all OpenStreetMap (osmdroid) setup. */
    public static final class OsmSetup {

        /** UiTM Shah Alam (approximate). */
        public static final double UITM_LAT = 3.0698;
        public static final double UITM_LNG = 101.5037;

        private OsmSetup() { }

        /** Call in Application.onCreate(), before any MapView is inflated. */
        public static void init(Context appContext) {
            IConfigurationProvider c = Configuration.getInstance();
            c.load(appContext, appContext.getSharedPreferences("osmdroid", Context.MODE_PRIVATE));
            // The OpenStreetMap tile servers require an identifying User-Agent.
            c.setUserAgentValue(BuildConfig.APPLICATION_ID + "/" + BuildConfig.VERSION_NAME);
            // Keep the tile cache inside the app's own cache folder, so no storage permission is
            // needed.
            File base = new File(appContext.getCacheDir(), "osmdroid");
            c.setOsmdroidBasePath(base);
            c.setOsmdroidTileCache(new File(base, "tiles"));
        }

        /** Common look and behaviour for every map in the app. */
        @SuppressLint("ClickableViewAccessibility")
        public static void styleMap(MapView map) {
            map.setTileSource(TileSourceFactory.MAPNIK);
            map.setMultiTouchControls(true);            // Pinch to zoom
            map.setTilesScaledToDpi(true);              // Readable street names on high-density screens
            map.getZoomController().setVisibility(CustomZoomButtonsController.Visibility.NEVER);
            map.setMinZoomLevel(5.0);
            map.setMaxZoomLevel(19.0);
            // OpenStreetMap data is free but must show the attribution.
            map.getOverlays().add(new CopyrightOverlay(map.getContext()));
            // When the map sits inside a ScrollView, stop the ScrollView from stealing map gestures.
            map.setOnTouchListener(new View.OnTouchListener() {
                @Override
                public boolean onTouch(View v, MotionEvent e) {
                    int a = e.getActionMasked();
                    v.getParent().requestDisallowInterceptTouchEvent(a != MotionEvent.ACTION_UP && a != MotionEvent.ACTION_CANCEL);
                    return false;
                }
            });
        }
    }

    // ============================================================
    // SECTION: MapIcons (was map/MapIcons.java)
    // ============================================================

    /** Small round dots used as markers, coloured with the app's status colours. */
    public static final class MapIcons {
        private MapIcons() { }

        /** A round dot in the given colour. */
        public static Drawable dot(Context ctx, int colorRes) {
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            int size = dp(ctx, 18);
            g.setSize(size, size);
            g.setColor(ContextCompat.getColor(ctx, colorRes));
            g.setStroke(dp(ctx, 3), Color.WHITE);   // White ring so the dot is visible on any street colour
            return g;
        }

        /** Blue "you are here" dot, as a Bitmap for MyLocationNewOverlay. */
        public static Bitmap myLocationDot(Context ctx) {
            Drawable d = dot(ctx, R.color.my_location);
            Bitmap b = Bitmap.createBitmap(d.getIntrinsicWidth(), d.getIntrinsicHeight(),
                    Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            d.setBounds(0, 0, c.getWidth(), c.getHeight());
            d.draw(c);
            return b;
        }

        /** The colour for a status. */
        public static int statusColor(String status) {
            if ("present".equals(status)) return R.color.present;
            if ("late".equals(status)) return R.color.late;
            return R.color.rejected;
        }

        /** Changes dp to pixels. */
        static int dp(Context ctx, int v) {
            return Math.round(v * ctx.getResources().getDisplayMetrics().density);
        }
    }

    // ============================================================
    // SECTION: VenuePinMap (was map/VenuePinMap.java)
    // ============================================================

    /**
     * Venue map: the venue pin, the attendance radius circle and (optionally) the user's own location.
     */
    public static class VenuePinMap {

        public interface Listener { void onPinMoved(double lat, double lng); }

        private final MapView map;
        private final Marker pin;
        private final Polygon circle;
        private MyLocationNewOverlay myLocation;
        private double radiusM;
        private boolean editable = true;
        private Listener listener;

        // Based on: osmdroid wiki "Markers, Lines and Polygons (Java)" (new Marker(map)) - https://github.com/osmdroid/osmdroid/wiki/Markers,-Lines-and-Polygons-(Java)
        public VenuePinMap(MapView map, double lat, double lng, double radiusM) {
            this.map = map;
            this.radiusM = radiusM;
            OsmSetup.styleMap(map);
            Context ctx = map.getContext();

            // Radius circle (gold, see-through).
            circle = new Polygon(map);
            int gold = ContextCompat.getColor(ctx, R.color.gold);
            circle.getFillPaint().setColor((gold & 0x00FFFFFF) | 0x33000000);  // 20% opacity fill
            circle.getOutlinePaint().setColor(gold);
            circle.getOutlinePaint().setStrokeWidth(4f);
            circle.setOnClickListener(new Polygon.OnClickListener() {
                @Override
                public boolean onClick(Polygon poly, MapView mv, GeoPoint pos) {
                    return false;
                }
            });                 // Let taps go through to the map

            // Venue pin.
            pin = new Marker(map);
            pin.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
            pin.setDraggable(true);
            pin.setInfoWindow(null);
            pin.setIcon(ContextCompat.getDrawable(ctx, R.drawable.ic_map_pin));  // Gold app pin
            pin.setOnMarkerClickListener(new Marker.OnMarkerClickListener() {
                @Override
                public boolean onMarkerClick(Marker m, MapView mv) {
                    return true;
                }
            });                        // No popup, no auto-centre
            pin.setOnMarkerDragListener(new Marker.OnMarkerDragListener() {
                @Override public void onMarkerDrag(Marker m) { drawCircle(m.getPosition()); }
                @Override public void onMarkerDragEnd(Marker m) { notifyMoved(m.getPosition()); }
                @Override public void onMarkerDragStart(Marker m) { }
            });

            // Tapping anywhere on the map moves the pin there.
            MapEventsOverlay taps = new MapEventsOverlay(new MapEventsReceiver() {
                @Override public boolean singleTapConfirmedHelper(GeoPoint p) {
                    if (!editable) return false;
                    setPin(p.getLatitude(), p.getLongitude(), false);
                    return true;
                }
                @Override public boolean longPressHelper(GeoPoint p) { return false; }
            });

            map.getOverlays().add(0, taps);   // Index 0 = receives taps last, after the pin
            map.getOverlays().add(circle);
            map.getOverlays().add(pin);
            map.getController().setZoom(17.0);
            setPin(lat, lng, false);
            map.getController().setCenter(new GeoPoint(lat, lng));
        }

        /** Sets who is told when the pin moves. */
        public void setListener(Listener l) { this.listener = l; }

        /**
         * Building mode (Class, Test, inside Club): the centre comes from /buildings, so the lecturer
         * cannot move the pin, only change the radius.
         */
        public void setEditable(boolean editable) {
            this.editable = editable;
            pin.setDraggable(editable);
        }

        /** Move the pin (from a search result, the map or "My location"). */
        public void setPin(double lat, double lng, boolean animate) {
            GeoPoint p = new GeoPoint(lat, lng);
            pin.setPosition(p);
            drawCircle(p);
            if (animate) {
                map.getController().animateTo(p, 17.5, 600L);
            }
            notifyMoved(p);
        }

        /** Called by the radius slider. */
        public void setRadius(double meters) {
            radiusM = meters;
            drawCircle(pin.getPosition());
        }

        /** Latitude of the pin. */
        public double getLat() { return pin.getPosition().getLatitude(); }
        /** Longitude of the pin. */
        public double getLng() { return pin.getPosition().getLongitude(); }
        /** Radius of the circle in metres. */
        public double getRadius() { return radiusM; }

        /** Shows the lecturer's own location as a blue dot. */
        public boolean showMyLocation() {
            Context ctx = map.getContext();
            if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                return false;
            }
            if (myLocation == null) {
                myLocation = new MyLocationNewOverlay(new GpsMyLocationProvider(ctx), map);
                // A blue dot instead of osmdroid's default person icon / direction arrow.
                Bitmap dot = MapIcons.myLocationDot(ctx);
                myLocation.setPersonIcon(dot);
                myLocation.setDirectionIcon(dot);
                myLocation.setPersonAnchor(0.5f, 0.5f);
                myLocation.setDirectionAnchor(0.5f, 0.5f);
                map.getOverlays().add(myLocation);
            }
            myLocation.enableMyLocation();
            map.invalidate();
            return true;
        }

        /** "Use my location" button: moves the pin to where the lecturer is standing now. */
        public void movePinToMyLocation(Runnable onNoFixYet) {
            if (myLocation == null && !showMyLocation()) { onNoFixYet.run(); return; }
            GeoPoint me = myLocation.getMyLocation();
            if (me != null) {
                setPin(me.getLatitude(), me.getLongitude(), true);
            } else {
                onNoFixYet.run();
                // Move as soon as the first GPS fix arrives (runs on a background thread, so post to
                // the UI thread).
                myLocation.runOnFirstFix(new Runnable() {
                    @Override
                    public void run() {
                        map.post(new Runnable() {
                            @Override
                            public void run() {
                                GeoPoint g = myLocation.getMyLocation();
                                if (g != null) {
                                    setPin(g.getLatitude(), g.getLongitude(), true);
                                }
                            }
                        });
                    }
                });
            }
        }

        /** The blue dot's position, or null before showMyLocation() or before the first GPS fix. */
        @Nullable
        public GeoPoint getMyLocation() {
            if (myLocation == null) {
                return null;
            }
            return myLocation.getMyLocation();
        }

        /** Student map: zooms out so the whole radius circle and the blue dot fit. */
        public void zoomToVenueAndMe() {
            if (myLocation == null) return;
            if (myLocation.getMyLocation() != null) {
                fitVenueAnd(myLocation.getMyLocation());
            } else {
                // runOnFirstFix runs on a background thread, so post to the UI thread.
                myLocation.runOnFirstFix(new Runnable() {
                    @Override
                    public void run() {
                        map.post(new Runnable() {
                            @Override
                            public void run() {
                                GeoPoint g = myLocation.getMyLocation();
                                if (g != null) {
                                    fitVenueAnd(g);
                                }
                            }
                        });
                    }
                });
            }
        }

        /** Zooms so the venue and this point are both visible. */
        private void fitVenueAnd(GeoPoint me) {
            List<GeoPoint> pts = new ArrayList<>(Polygon.pointsAsCircle(pin.getPosition(), radiusM));
            pts.add(me);
            BoundingBox box = BoundingBox.fromGeoPointsSafe(pts).increaseByScale(1.3f);
            map.post(new Runnable() {
                @Override
                public void run() {
                    map.zoomToBoundingBox(box, true);
                }
            });
        }

        // ---- lifecycle: call from the Fragment / Activity
        public void onResume() {
            map.onResume();
            if (myLocation != null) {
                myLocation.enableMyLocation();
            }
        }

        /** Call from the page's onPause. */
        public void onPause() {
            if (myLocation != null) {
                myLocation.disableMyLocation();
            }
            map.onPause();
        }

        /** Call when the page closes. */
        public void onDestroyView() {
            map.onDetach();
        }

        /** Draws the check-in circle around the pin. */
        private void drawCircle(GeoPoint centre) {
            circle.setPoints(Polygon.pointsAsCircle(centre, radiusM));
            map.invalidate();
        }

        /** Tells the page where the pin is now. */
        private void notifyMoved(GeoPoint p) {
            map.invalidate();
            if (listener != null) {
                listener.onPinMoved(p.getLatitude(), p.getLongitude());
            }
        }
    }

    // ============================================================
    // SECTION: LiveCheckInMap (was map/LiveCheckInMap.java)
    // ============================================================

    /** Small map on the lecturer's Live Monitor page. */
    public static class LiveCheckInMap {

        private final MapView map;
        private final Context ctx;
        private final Map<String, Marker> markers = new HashMap<>();
        private final List<GeoPoint> allPoints = new ArrayList<>();
        private final Polygon circle;
        private GeoPoint venue;

        public LiveCheckInMap(MapView map) {
            this.map = map;
            this.ctx = map.getContext();
            OsmSetup.styleMap(map);
            circle = new Polygon(map);
            int gold = ContextCompat.getColor(ctx, R.color.gold);
            circle.getFillPaint().setColor((gold & 0x00FFFFFF) | 0x26000000);
            circle.getOutlinePaint().setColor(gold);
            circle.getOutlinePaint().setStrokeWidth(4f);
            circle.setOnClickListener(new Polygon.OnClickListener() {
                @Override
                public boolean onClick(Polygon poly, MapView mv, GeoPoint pos) {
                    return false;
                }
            });
            map.getOverlays().add(circle);
            map.getController().setZoom(17.0);
        }

        /** Draw the venue and its radius (from the session). */
        // Based on: osmdroid Polygon.pointsAsCircle (circle around a point) - https://github.com/osmdroid/osmdroid/blob/master/osmdroid-android/src/main/java/org/osmdroid/views/overlay/Polygon.java
        public void setVenue(double lat, double lng, double radiusM) {
            venue = new GeoPoint(lat, lng);
            circle.setPoints(Polygon.pointsAsCircle(venue, radiusM));
            map.getController().setCenter(venue);
            map.invalidate();
        }

        /** Replace all dots. */
        // Based on: osmdroid wiki "Markers, Lines and Polygons (Java)" (new Marker(map)) - https://github.com/osmdroid/osmdroid/wiki/Markers,-Lines-and-Polygons-(Java)
        public void setPoints(List<CheckInPoint> points) {
            for (Marker m : markers.values()) { m.closeInfoWindow(); map.getOverlays().remove(m); }
            markers.clear();
            allPoints.clear();
            for (CheckInPoint p : points) {
                Marker m = new Marker(map);
                GeoPoint g = new GeoPoint(p.lat, p.lng);
                m.setPosition(g);
                m.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER);
                m.setIcon(MapIcons.dot(ctx, MapIcons.statusColor(p.status)));
                m.setTitle(p.name);
                m.setSnippet(ctx.getString(label(p.status)) + " - " + Formats.time(p.time));
                m.setSubDescription(ctx.getString(R.string.live_map_distance, Math.round(p.distanceM)));
                map.getOverlays().add(m);
                markers.put(p.uid, m);
                allPoints.add(g);
            }
            map.invalidate();
        }

        /** Fly to one student's check-in location and open the name bubble. */
        public boolean focusStudent(String uid) {
            Marker m = markers.get(uid);
            if (m == null) return false;
            for (Marker other : markers.values()) {
                other.closeInfoWindow();
            }
            map.getController().animateTo(m.getPosition(), 18.5, 700L);
            m.showInfoWindow();
            return true;
        }

        /** Zoom out so the venue and every dot fit on screen. */
        public void showAll() {
            List<GeoPoint> pts = new ArrayList<>(allPoints);
            if (venue != null) {
                pts.add(venue);
            }
            if (pts.size() < 2) { if (venue != null) {
                map.getController().animateTo(venue, 17.0, 500L);
            } return; }
            BoundingBox box = BoundingBox.fromGeoPointsSafe(pts).increaseByScale(1.3f);
            map.post(new Runnable() {
                @Override
                public void run() {
                    map.zoomToBoundingBox(box, true);
                }
            });
        }

        // ---- lifecycle
        public void onResume() {
            map.onResume();
        }

        /** Call from the page's onPause. */
        public void onPause() {
            map.onPause();
        }

        /** Call when the page closes. */
        public void onDestroyView() {
            map.onDetach();
        }

        /** The text for a status. */
        private static int label(String status) {
            if ("present".equals(status)) return R.string.status_present;
            if ("late".equals(status)) return R.string.status_late;
            return R.string.status_rejected;
        }

        /** Builds the dots from Firebase. */
        public static List<CheckInPoint> fromSnapshots(DataSnapshot attendance, DataSnapshot attempts, Map<String, String> names) {
            Map<String, CheckInPoint> byUid = new HashMap<>();
            for (DataSnapshot s : attendance.getChildren()) {
                Double lat = s.child("lat").getValue(Double.class);
                Double lng = s.child("lng").getValue(Double.class);
                if (lat == null || lng == null) continue;                       // Manual or absent: no location
                String status = s.child("status").getValue(String.class);
                if (!"present".equals(status) && !"late".equals(status)) continue;
                byUid.put(s.getKey(), new CheckInPoint(s.getKey(), nameOf(names, s.getKey()), status, lat, lng,
                        num(s.child("distance")), longOf(s.child("time"))));
            }
            for (DataSnapshot a : attempts.getChildren()) {
                String uid = a.child("uid").getValue(String.class);
                String result = a.child("result").getValue(String.class);
                Double lat = a.child("lat").getValue(Double.class);
                Double lng = a.child("lng").getValue(Double.class);
                if (uid == null || lat == null || lng == null) continue;
                if ("present".equals(result) || "late".equals(result) || "accepted".equals(result)) continue;
                CheckInPoint existing = byUid.get(uid);
                long t = longOf(a.child("time"));
                // Only show a rejected dot if the student has no accepted check-in, and keep the newest
                // attempt.
                if (existing == null || ("rejected".equals(existing.status) && t > existing.time)) {
                    byUid.put(uid, new CheckInPoint(uid, nameOf(names, uid), "rejected", lat, lng, num(a.child("distance")), t));
                }
            }
            return new ArrayList<>(byUid.values());
        }

        /** The student's name, or "Student" if not loaded. */
        private static String nameOf(Map<String, String> names, String uid) {
            String n = names.get(uid);
            if (n == null) {
                return "Student";
            }
            return n;
        }

        /** A decimal number from the database, or 0 if it is missing. */
        private static double num(DataSnapshot s) {
            Double d = s.getValue(Double.class);
            if (d == null) return 0;
            return d;
        }

        /** A whole number from the database, or 0 if it is missing. */
        private static long longOf(DataSnapshot s) {
            Long l = s.getValue(Long.class);
            if (l == null) return 0;
            return l;
        }
    }

    // ============================================================
    // SECTION: CheckInPoint (was map/CheckInPoint.java)
    // ============================================================

    /** Where one student checked in (or tried to). */
    public static class CheckInPoint {
        public final String uid;
        public final String name;
        public final String status;   // "present", "late" or "rejected"
        public final double lat;
        public final double lng;
        public final double distanceM;
        public final long time;

        public CheckInPoint(String uid, String name, String status, double lat, double lng, double distanceM, long time) {
            this.uid = uid;
            this.name = name;
            this.status = status;
            this.lat = lat;
            this.lng = lng;
            this.distanceM = distanceM;
            this.time = time;
        }
    }

    // ============================================================
    // SECTION: PhotonSearch (was map/PhotonSearch.java)
    // ============================================================

    /**
     * Search-as-you-type place search using Photon (https://photon.komoot.io), a free geocoder built on
     * OpenStreetMap data.
     */
    public static class PhotonSearch {
    
        public interface Callback {
            void onResults(List<PlaceResult> results);
            void onError(String message);
        }
    
        private static final String BASE = "https://photon.komoot.io/api/";
        private static final long DEBOUNCE_MS = 450;
        private static final int MIN_CHARS = 3;
    
        private final ExecutorService io = Executors.newSingleThreadExecutor();
        private final Handler main = new Handler(Looper.getMainLooper());
        private final String userAgent;
        private Runnable pending;
        private int latestRequest = 0; // Only touched on the main thread
    
        public PhotonSearch(String userAgent) {
            this.userAgent = userAgent;
        }
    
        /** Call from a TextWatcher on every change. */
        public void searchDebounced(String query, Callback cb) {
            if (pending != null) {
                main.removeCallbacks(pending);
            }
            String q;
            if (query == null) {
                q = "";
            } else {
                q = query.trim();
            }
            if (q.length() < MIN_CHARS) {
                latestRequest++;                       // Cancel any older answer
                cb.onResults(Collections.emptyList());
                return;
            }
            pending = new Runnable() {
                @Override
                public void run() {
                    startSearch(q, cb);
                }
            };
            main.postDelayed(pending, DEBOUNCE_MS);
        }
    
        /** Stops searching when the page closes. */
        public void shutdown() {
            if (pending != null) {
                main.removeCallbacks(pending);
            }
            io.shutdownNow();
        }
    
        /** Asks the server on a background thread, then answers on the main thread. */
        private void startSearch(String q, Callback cb) {
            latestRequest++;
            final int id = latestRequest;
            io.execute(new Runnable() {
                @Override
                public void run() {
                    try {
                        List<PlaceResult> list = fetch(q);
                        main.post(new Runnable() {
                            @Override
                            public void run() {
                                if (id == latestRequest) {
                                    cb.onResults(list);
                                }
                            }
                        });
                    } catch (Exception e) {
                        main.post(new Runnable() {
                            @Override
                            public void run() {
                                if (id == latestRequest) {
                                    cb.onError("Search is not available. Check your internet connection.");
                                }
                            }
                        });
                    }
                }
            });
        }
    
        /** Asks the Photon server and reads its answer. */
        // Based on: komoot/photon API docs (q, limit, lat/lon) - https://github.com/komoot/photon/blob/master/docs/api-v1.md
        private List<PlaceResult> fetch(String q) throws Exception {
            // lat/lon bias: results near UiTM Shah Alam come first.
            String url = BASE + "?q=" + URLEncoder.encode(q, "UTF-8")
                    + "&limit=10&lat=" + OsmSetup.UITM_LAT + "&lon=" + OsmSetup.UITM_LNG;
            HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
            con.setRequestProperty("User-Agent", userAgent);
            con.setConnectTimeout(8000);
            con.setReadTimeout(8000);
            try {
                if (con.getResponseCode() != 200) throw new Exception("HTTP " + con.getResponseCode());
                StringBuilder sb = new StringBuilder();
                try (BufferedReader r = new BufferedReader(new InputStreamReader(con.getInputStream(), StandardCharsets.UTF_8))) {
                    String line = r.readLine();
                    while (line != null) {
                        sb.append(line);
                        line = r.readLine();
                    }
                }
                return parse(sb.toString());
            } finally {
                con.disconnect();
            }
        }
    
        /** Photon returns GeoJSON. */
        static List<PlaceResult> parse(String json) throws Exception {
            List<PlaceResult> out = new ArrayList<>();
            JSONArray features = new JSONObject(json).optJSONArray("features");
            if (features == null) return out;
            for (int i = 0; i < features.length(); i++) {
                JSONObject f = features.getJSONObject(i);
                JSONObject p = f.optJSONObject("properties");
                JSONObject geometry = f.optJSONObject("geometry");
                JSONArray c;
                if (geometry == null) {
                    c = null;
                } else {
                    c = geometry.optJSONArray("coordinates");
                }
                if (p == null || c == null || c.length() < 2) continue;
                if (!"MY".equalsIgnoreCase(p.optString("countrycode", "MY"))) continue; // Malaysia only
    
                String name = p.optString("name", "");
                String street = p.optString("street", "");
                String house = p.optString("housenumber", "");
                // The place name, or the address if it has no name.
                String title = name;
                if (name.isEmpty()) {
                    String address = street;
                    if (!house.isEmpty()) {
                        address = house + " " + street;
                    }
                    title = address.trim();
                }
                if (title.isEmpty()) continue;
    
                // Subtitle: street, district, city, state without repeats.
                Set<String> parts = new LinkedHashSet<>();
                for (String k : new String[]{"street", "district", "locality", "city", "state"}) {
                    String v = p.optString(k, "");
                    if (!v.isEmpty() && !v.equalsIgnoreCase(title)) {
                        parts.add(v);
                    }
                }
                out.add(new PlaceResult(title, String.join(", ", parts), c.getDouble(1), c.getDouble(0)));
                if (out.size() == 8) break;
            }
            return out;
        }
    }

    // ============================================================
    // SECTION: PlaceResult (was map/PlaceResult.java)
    // ============================================================

    /** One suggestion returned by the place search. */
    public static class PlaceResult {
        public final String title;     // e.g. "i-City"
        public final String subtitle;  // e.g. "Seksyen 7, Shah Alam, Selangor"
        public final double lat;
        public final double lng;

        public PlaceResult(String title, String subtitle, double lat, double lng) {
            this.title = title;
            this.subtitle = subtitle;
            this.lat = lat;
            this.lng = lng;
        }

        /** Text saved in the session as the place name, e.g. "i-City, Seksyen 7, Shah Alam". */
        public String fullName() {
            if (subtitle == null || subtitle.isEmpty()) {
                return title;
            }
            return title + ", " + subtitle;
        }
    }

    // ============================================================
    // SECTION: PlaceSuggestionAdapter (was map/PlaceSuggestionAdapter.java)
    // ============================================================

    /** The list of place suggestions under the search box. */
    // Based on: Android docs "Create dynamic lists with RecyclerView" (Adapter + ViewHolder) - https://developer.android.com/develop/ui/views/layout/recyclerview
    public static class PlaceSuggestionAdapter extends RecyclerView.Adapter<PlaceSuggestionAdapter.VH> {

        public interface OnPick { void onPick(PlaceResult place); }

        private final List<PlaceResult> items = new ArrayList<>();
        private final OnPick onPick;

        public PlaceSuggestionAdapter(OnPick onPick) { this.onPick = onPick; }

        /** Replaces the whole list (every search returns new results), so a full refresh is right. */
        @SuppressLint("NotifyDataSetChanged")
        public void submit(List<PlaceResult> list) {
            items.clear();
            items.addAll(list);
            notifyDataSetChanged();
        }

        @NonNull @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_place_suggestion, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            PlaceResult p = items.get(position);
            h.title.setText(p.title);
            h.subtitle.setText(p.subtitle);
            if (p.subtitle.isEmpty()) {
                h.subtitle.setVisibility(View.GONE);
            } else {
                h.subtitle.setVisibility(View.VISIBLE);
            }
            h.itemView.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    onPick.onPick(p);
                }
            });
        }

        @Override public int getItemCount() { return items.size(); }

        static class VH extends RecyclerView.ViewHolder {
            final TextView title, subtitle;
            VH(View v) {
                super(v);
                title = v.findViewById(R.id.tvPlaceTitle);
                subtitle = v.findViewById(R.id.tvPlaceSubtitle);
            }
        }
    }
}
