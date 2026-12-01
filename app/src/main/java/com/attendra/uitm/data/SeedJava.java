package com.attendra.uitm.data;

import com.attendra.uitm.helpers.Callback;

import com.attendra.uitm.helpers.FirebaseHelper;

import com.attendra.uitm.model.Club;
import com.attendra.uitm.model.Group;
import com.attendra.uitm.model.Programme;
import com.google.firebase.database.DataSnapshot;

import java.util.ArrayList;
import java.util.List;

/**
 * Reads the static seed lists (programmes, groups, clubs) that the admin imported from
 * seed/attendra_seed.json.
 */
public class SeedJava {

    // ============================================================
    // [READ] Get the list of programmes
    // ============================================================
    public void loadProgrammes(Callback<List<Programme>> callback) {
        FirebaseHelper.Db.readOnce(FirebaseHelper.Db.root().child("programmes"), new Callback<DataSnapshot>() {
            @Override
            public void onSuccess(DataSnapshot snapshot) {
                List<Programme> list = new ArrayList<>();
                for (DataSnapshot child : snapshot.getChildren()) {
                    Programme p = child.getValue(Programme.class);
                    if (p != null) {
                        if (p.code == null) {
                            p.code = child.getKey();
                        }
                        list.add(p);
                    }
                }
                callback.onSuccess(list);
            }

            @Override
            public void onError(String message) {
                callback.onError(message);
            }
        });
    }

    // ============================================================
    // [READ] Get the list of groups
    // ============================================================
    public void loadGroups(Callback<List<Group>> callback) {
        FirebaseHelper.Db.readOnce(FirebaseHelper.Db.root().child("groups"), new Callback<DataSnapshot>() {
            @Override
            public void onSuccess(DataSnapshot snapshot) {
                List<Group> list = new ArrayList<>();
                for (DataSnapshot child : snapshot.getChildren()) {
                    Group g = child.getValue(Group.class);
                    if (g != null) {
                        g.id = child.getKey();
                        list.add(g);
                    }
                }
                callback.onSuccess(list);
            }

            @Override
            public void onError(String message) {
                callback.onError(message);
            }
        });
    }

    // ============================================================
    // [READ] Get the list of clubs
    // ============================================================
    public void loadClubs(Callback<List<Club>> callback) {
        FirebaseHelper.Db.readOnce(FirebaseHelper.Db.root().child("clubs"), new Callback<DataSnapshot>() {
            @Override
            public void onSuccess(DataSnapshot snapshot) {
                List<Club> list = new ArrayList<>();
                for (DataSnapshot child : snapshot.getChildren()) {
                    Club c = child.getValue(Club.class);
                    if (c != null) {
                        c.id = child.getKey();
                        list.add(c);
                    }
                }
                callback.onSuccess(list);
            }

            @Override
            public void onError(String message) {
                callback.onError(message);
            }
        });
    }
}
