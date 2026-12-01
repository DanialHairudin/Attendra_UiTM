package com.attendra.uitm.data;

import com.attendra.uitm.helpers.FirebaseHelper;

import com.attendra.uitm.helpers.Callback;

import androidx.annotation.NonNull;

import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.Query;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.List;

/**
 * Keeps track of live database listeners (ValueEventListeners) so a screen can remove all of them
 * at once.
 */
public class Subscriptions {

    /** One attached listener. */
    public final class Handle {
        private final Query query;
        private final ValueEventListener listener;

        private Handle(Query query, ValueEventListener listener) {
            this.query = query;
            this.listener = listener;
        }

        /** Stops this listener. */
        public void remove() {
            query.removeEventListener(listener);
            handles.remove(this);
        }
    }

    private final List<Handle> handles = new ArrayList<>();

    /**
     * Calls onSuccess with the current value straight away, then again every time the data changes.
     */
    public Handle listen(Query query, Callback<DataSnapshot> callback) {
        ValueEventListener listener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                callback.onSuccess(snapshot);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                callback.onError(FirebaseHelper.AuthErrors.database(error));
            }
        };
        query.addValueEventListener(listener);
        Handle handle = new Handle(query, listener);
        handles.add(handle);
        return handle;
    }

    /** Removes every listener added through this object. */
    public void clear() {
        for (Handle h : new ArrayList<>(handles)) {
            h.remove();
        }
    }
}
