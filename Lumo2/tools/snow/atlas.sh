set -eu
base=snow/Snow/textures
for name in skin_diffuse.1001 hair_diffuse shirt_diffuse skin_diffuse.1002 skin_diffuse.1003 pants_diffuse shoes_diffuse;do
 case "$name" in skin_diffuse.1001|hair*|shirt*) sz=1024;;*) sz=512;;esac
 convert "$base/$name.png" -alpha off -resize ${sz}x${sz}! -strip -depth 8 "snow/$name.miff"
done
cd snow
convert skin_diffuse.1001.miff hair_diffuse.miff +append top.miff
convert skin_diffuse.1002.miff skin_diffuse.1003.miff +append sub.miff
convert pants_diffuse.miff shoes_diffuse.miff +append sub2.miff
convert sub.miff sub2.miff -append quad.miff
convert shirt_diffuse.miff quad.miff +append lower.miff
convert top.miff lower.miff -append -sampling-factor 4:4:4 -quality 96 ../Lumo2/assets/snow.jpg
convert ../Lumo2/assets/snow.jpg -resize 320x320 atlas.jpg
