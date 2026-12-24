package com.aura.touchless;

/** All distances used for classification are in units of image width. */
final class Signals {
    enum Pose { POINT, TWO, PALM, FIST, OTHER }

    static final class Hand {
        final float x, y, gap, span, scale;
        final Pose pose;
        float[] shape;
        Hand(float x, float y, float gap, Pose pose) {
            this(x,y,gap,pose,0);
        }
        Hand(float x,float y,float gap,Pose pose,float span) {
            this(x,y,gap,pose,span,.24f);
        }
        Hand(float x,float y,float gap,Pose pose,float span,float scale) {
            this.scale=scale;
            this.span=span;
            this.x = x;
            this.y = y;
            this.gap = gap;
            this.pose = pose;
        }
    }

    static final class Eyes {
        final float x, y, right, left;
        float smile, brow;
        Eyes(float x, float y, float right, float left) {
            this.x = x;
            this.y = y;
            this.right = right;
            this.left = left;
        }
        boolean usable() {
            return right > .10f && left > .10f;
        }
    }

    static float length(float[] p, int a, int b) {
        return (float) Math.hypot(p[2*a] - p[2*b], p[2*a+1] - p[2*b+1]);
    }

    private static boolean up(float[] p, int tip, float palm) {
        // A finger can be tilted or slightly bent. Compare its distal segment
        // with its base instead of depending on a perfectly vertical fingertip.
        float proximal=length(p,tip-2,tip-3), distal=length(p,tip,tip-2);
        float straight=length(p,tip,tip-3);
        return straight>.86f*(proximal+distal) && distal>.105f*palm
                && length(p,tip,0)>length(p,tip-2,0)+.095f*palm;
    }

    static Hand hand(float[] p, float aspect) {
        if (p == null || p.length < 42 || aspect <= 0) return null;
        float palm = Math.max(length(p, 5, 17), length(p, 0, 9));
        if (palm < .075f || !Float.isFinite(palm)) return null;
        boolean i = up(p, 8, palm), m = up(p, 12, palm);
        boolean r = up(p, 16, palm), l = up(p, 20, palm);
        float gap = length(p, 4, 8) / palm;
        float x = 1f-p[16], y = p[17]/aspect; // Mirror the front camera once.
        if (!Float.isFinite(x + y + gap)) return null;
        Pose pose = Pose.OTHER;
        if (i && m && r && l) pose = Pose.PALM;
        else if (i && m && !r && !l) pose = Pose.TWO;
        else if (i && !m) pose = Pose.POINT;
        else if (!i && !m && !r && !l) {
            int folded=0;
            for (int tip=8;tip<=20;tip+=4) {
                if (length(p,tip,0)<1.28f*palm && (length(p,tip,tip-3)<.70f*palm
                        || length(p,tip,0)<length(p,tip-2,0))) folded++;
            }
            if (folded>=3) pose=Pose.FIST;
        }
        if (pose==Pose.TWO) {
            // Use the midpoint so a symmetric spread is distinct from a swipe.
            x=1f-(p[16]+p[24])*.5f;
            y=(p[17]+p[25])*.5f/aspect;
            return new Hand(x,y,gap,pose,length(p,8,12)/palm,palm);
        }
        Hand h=new Hand(x,y,gap,pose,0,palm);
        if(pose==Pose.OTHER && gap>.52f) h.shape=PoseBank.features(p,palm);
        return h;
    }

    // Project iris displacement into an eye-local basis to compensate for roll.
    private static float[] eye(float[] p, int a, int b, int iris, int top, int bottom) {
        float d = length(p, a, b);
        if (d < .024f) return null;
        float ux = (p[2*b]-p[2*a])/d, uy = (p[2*b+1]-p[2*a+1])/d;
        float x = (p[2*iris] - (p[2*a]+p[2*b])*.5f)/d;
        float y = (p[2*iris+1] - (p[2*a+1]+p[2*b+1])*.5f)/d;
        return new float[]{ux*x+uy*y, -uy*x+ux*y, length(p, top, bottom)/d};
    }

    static Eyes eyes(float[] p) {
        if (p == null || p.length < 956) return null;
        float[] r = eye(p, 33, 133, 468, 159, 145);
        float[] l = eye(p, 362, 263, 473, 386, 374);
        if (r == null || l == null) return null;
        float x = (r[0]+l[0])*.5f, y = (r[1]+l[1])*.5f;
        if (!Float.isFinite(x+y+r[2]+l[2]) || Math.abs(x) > .56f || Math.abs(y) > .6f) return null;
        return new Eyes(x, y, r[2], l[2]);
    }

    // Nose displacement in a roll-corrected basis anchored at outer eye corners.
    static Eyes head(float[] p) {
        if (p==null || p.length<956) return null;
        float span=length(p,33,263);
        if (!Float.isFinite(span) || span<.08f) return null;
        float dx=p[526]-p[66], dy=p[527]-p[67];
        float nx=p[2]-(p[66]+p[526])*.5f, ny=p[3]-(p[67]+p[527])*.5f;
        float x=(nx*dx+ny*dy)/(span*span);
        float y=(ny*dx-nx*dy)/(span*span)-.28f;
        float right=length(p,159,145)/length(p,33,133);
        float left=length(p,386,374)/length(p,362,263);
        if (!Float.isFinite(x+y+right+left) || Math.abs(x)>.55f || Math.abs(y)>.55f) return null;
        return new Eyes(x,y,right,left);
    }
}
